package com.sterul.opencookbookapiserver.services.diary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DishIngredient;
import com.sterul.opencookbookapiserver.entities.diary.DishState;
import com.sterul.opencookbookapiserver.entities.diary.UsedOpenFoodFactsProduct;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.DishIngredientRepository;
import com.sterul.opencookbookapiserver.services.IngredientService;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsProduct;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsService;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.GramsResolver;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutritionCalculator;

/** Keeps track of what goes into a dish while it is cooked. Everybody at home sees and changes the same one. */
@Service
@Transactional
public class CookingService {

    private static final int MOST_INGREDIENTS = 100;

    private final CookedDishRepository dishes;
    private final DishIngredientRepository dishIngredients;
    private final HomeDishes homeDishes;
    private final DishContents contents;
    private final KitchenPots pots;
    private final DiaryProductService products;
    private final IngredientService ingredients;
    private final RecipeService recipes;
    private final UnbrandedFoods unbranded;
    private final OpenFoodFactsService openFoodFacts;
    private final GramsResolver grams;

    public CookingService(CookedDishRepository dishes, DishIngredientRepository dishIngredients, HomeDishes homeDishes,
            DishContents contents, KitchenPots pots, DiaryProductService products, IngredientService ingredients,
            RecipeService recipes, UnbrandedFoods unbranded, OpenFoodFactsService openFoodFacts, GramsResolver grams) {
        this.dishes = dishes;
        this.dishIngredients = dishIngredients;
        this.homeDishes = homeDishes;
        this.contents = contents;
        this.pots = pots;
        this.products = products;
        this.ingredients = ingredients;
        this.recipes = recipes;
        this.unbranded = unbranded;
        this.openFoodFacts = openFoodFacts;
        this.grams = grams;
    }

    /**
     * @param current    what somebody is cooking of the recipe that day; null for nothing
     * @param remembered the last time somebody wanted it remembered; null for never
     */
    public record RecipeDishes(CookedDishView current, CookedDishView remembered) {
    }

    /**
     * @param title         without a recipe; may be empty
     * @param plannedMealId the meal of the week plan it is, for a dish without a recipe
     */
    public record NewDish(Long recipeId, String title, int servings, LocalDate cookedOn, boolean likeLastTime,
            String plannedMealId) {
    }

    /**
     * What is null stays as it is.
     *
     * @param notEatingYet offers it every day until somebody eats from it
     */
    public record DishChange(String title, Integer servings, Boolean remembered, boolean notEatingYet) {
    }

    /**
     * @param productId            the product that is used; null for the ingredient's average values
     * @param openFoodFactsBarcode or the one of Open Food Facts
     * @param keepsOpenFoodFacts   for an app that can't say one: the same ingredient keeps the one it has
     * @param step                 where it was added; only counts for a new ingredient
     */
    public record IngredientChange(String name, Float amount, String unit, Long productId,
            String openFoodFactsBarcode, boolean keepsOpenFoodFacts, Integer step, boolean leftOut) {
    }

    /** @param plans every plan the person can see, their own first */
    @Transactional(readOnly = true)
    public RecipeDishes ofRecipe(Long recipeId, LocalDate day, CookpalUser user, List<PlanScope> plans) {
        var recipe = recipes.getRecipeFor(recipeId, user);
        var current = homeDishes.of(recipe, day, user, plans);
        return new RecipeDishes(
                current.getState() == DishState.COOKING ? view(current) : null,
                lastRemembered(recipe, user, plans).map(this::view).orElse(null));
    }

    @Transactional(readOnly = true)
    public CookedDishView get(Long dishId, CookpalUser user, List<PlanScope> plans) {
        return view(homeDishes.get(dishId, user, plans));
    }

    /** Whoever starts second at home joins the first. A dish that is done stays as it is: cooking again is a new one. */
    public CookedDishView start(NewDish started, CookpalUser user, List<PlanScope> plans) {
        return view(started.recipeId() == null ? withoutRecipe(started, user, plans) : ofRecipe(started, user, plans));
    }

    public CookedDishView change(Long dishId, DishChange change, CookpalUser user, List<PlanScope> plans) {
        var dish = homeDishes.getForUpdate(dishId, user, plans);
        if (dish.getRecipe() == null && change.title() != null) {
            dish.setTitle(change.title().strip());
        }
        if (change.servings() != null) {
            dish.setServings(change.servings());
        }
        if (change.remembered() != null) {
            dish.setRemembered(change.remembered());
        }
        if (change.notEatingYet()) {
            dish.setState(DishState.KEPT);
        }
        return view(dish);
    }

    public CookedDishView changePot(Long dishId, Long potId, CookpalUser user, List<PlanScope> plans) {
        var dish = homeDishes.getForUpdate(dishId, user, plans);
        dish.setPot(potId == null ? null : pots.get(potId, user, plans));
        return view(dish);
    }

    /** Whoever changes an ingredient last is right. */
    public CookedDishView putIngredient(Long dishId, String lineId, IngredientChange change, CookpalUser user,
            List<PlanScope> plans) {
        var dish = homeDishes.getForUpdate(dishId, user, plans);
        var line = lineOf(dish, lineId).orElseGet(() -> newLine(dish, lineId, change.step()));
        var openFoodFactsProduct = openFoodFactsProductOf(line, change);
        line.setIngredient(ingredientOf(line, change.name(), user));
        line.setAmount(change.amount());
        line.setUnit(change.unit());
        line.setProduct(productOf(line, change.productId(), user));
        line.setOpenFoodFactsProduct(openFoodFactsProduct);
        line.setLeftOut(change.leftOut());
        noteFromRecipe(line, WrittenLines.of(dish).needOf(line));
        if (line.getDish() == null) {
            dish.add(line);
        }
        dishes.flush();
        return view(dish);
    }

    /** The recipe's own ingredients can only be left out, or the next time would bring them back. */
    public CookedDishView removeIngredient(Long dishId, String lineId, CookpalUser user, List<PlanScope> plans) {
        var dish = homeDishes.getForUpdate(dishId, user, plans);
        lineOf(dish, lineId).ifPresent(line -> {
            if (line.getRecipeIngredient() != null) {
                throw invalid("An ingredient of the recipe is left out, not removed");
            }
            dish.getIngredients().remove(line);
        });
        return view(dish);
    }

    public void delete(Long dishId, CookpalUser user, List<PlanScope> plans) {
        dishes.delete(homeDishes.get(dishId, user, plans));
    }

    /** Only once, however often somebody finishes the dish. */
    public void keepAsRecipe(Long dishId, CookpalUser user, List<PlanScope> plans) {
        var dish = homeDishes.getForUpdate(dishId, user, plans);
        if (dish.getRecipe() != null || dish.getTitle().isEmpty()) {
            throw invalid("Only a dish with a name and without a recipe becomes one");
        }
        if (dish.isRemembered()) {
            return;
        }
        recipes.createNewRecipe(Recipe.builder().title(dish.getTitle()).servings(dish.getServings()).owner(user)
                .neededIngredients(dish.usedIngredients().stream().map(DishIngredient::asNeed).toList()).build());
        dish.setRemembered(true);
    }

    /** @param unchangedSince a dish for an earlier day may have been started just now */
    public int forgetUnfinished(Instant unchangedSince) {
        return dishes.deleteUnfinished(unchangedSince);
    }

    private CookedDish ofRecipe(NewDish started, CookpalUser user, List<PlanScope> plans) {
        var latest = homeDishes.ofForUpdate(started.recipeId(), started.cookedOn(), user, plans);
        if (latest.getState() == DishState.COOKING) {
            return latest;
        }
        var dish = latest.isCookedAsWritten() ? latest : homeDishes.notStored(latest.getRecipe(), started.cookedOn(), plans);
        dish.setServings(started.servings());
        dish.setState(DishState.COOKING);
        var last = started.likeLastTime() ? lastRemembered(dish.getRecipe(), user, plans) : Optional.<CookedDish>empty();
        last.ifPresentOrElse(remembered -> fillLike(remembered, dish), () -> fillAsWritten(dish));
        return dishes.saveAndFlush(dish);
    }

    private CookedDish withoutRecipe(NewDish started, CookpalUser user, List<PlanScope> plans) {
        var home = started.plannedMealId() == null ? HomeDishes.homeOf(plans)
                : homeDishes.scopeForUpdateOf(started.plannedMealId(), user, plans);
        var known = started.plannedMealId() == null ? Optional.<CookedDish>empty()
                : dishes.findOfMeal(started.plannedMealId(), user, HomeDishes.householdsOf(plans))
                        .filter(dish -> dish.getState() == DishState.COOKING);
        return known.orElseGet(() -> {
            var dish = new CookedDish();
            home.assignTo(dish);
            dish.setTitle(started.title() == null ? "" : started.title().strip());
            dish.setCookedOn(started.cookedOn());
            dish.setServings(started.servings());
            dish.setPlannedMealId(started.plannedMealId());
            dish.setState(DishState.COOKING);
            return dishes.saveAndFlush(dish);
        });
    }

    private static void fillAsWritten(CookedDish dish) {
        dish.getRecipe().getNeededIngredients().forEach(need -> add(dish, fromRecipe(dish, need)));
    }

    /** In the recipe's order: with what the recipe got since, without what it lost, and then what was added. */
    private static void fillLike(CookedDish last, CookedDish dish) {
        var written = WrittenLines.of(last);
        var factor = (double) dish.getServings() / last.getServings();
        for (var index = 0; index < dish.getRecipe().getNeededIngredients().size(); index++) {
            var place = index;
            add(dish, last.getIngredients().stream().filter(line -> Objects.equals(written.indexOf(line), place)).findFirst()
                    .map(line -> line.scaledBy(factor))
                    .orElseGet(() -> fromRecipe(dish, dish.getRecipe().getNeededIngredients().get(place))));
        }
        last.getIngredients().stream().filter(line -> line.getRecipeIngredient() == null)
                .forEach(line -> add(dish, line.scaledBy(factor)));
    }

    private static DishIngredient fromRecipe(CookedDish dish, IngredientNeed need) {
        return DishIngredient.of(need).scaledBy(dish.timesTheRecipe());
    }

    private static void add(CookedDish dish, DishIngredient line) {
        line.setId(UUID.randomUUID().toString());
        dish.add(line);
    }

    private DishIngredient newLine(CookedDish dish, String lineId, Integer step) {
        if (dish.getIngredients().size() >= MOST_INGREDIENTS) {
            throw invalid("Too many ingredients");
        }
        if (dishIngredients.existsById(lineId)) {
            throw new ElementNotFound();
        }
        var line = new DishIngredient();
        line.setId(lineId);
        line.setStep(step);
        return line;
    }

    private static Optional<DishIngredient> lineOf(CookedDish dish, String lineId) {
        return dish.getIngredients().stream().filter(line -> line.getId().equals(lineId)).findFirst();
    }

    /** What the line already has or stands for may be somebody else's at home; anything new is the cook's own. */
    private Ingredient ingredientOf(DishIngredient line, String name, CookpalUser cook) {
        var tidy = IngredientNames.tidy(name);
        return Stream.of(line.getIngredient(), line.getRecipeIngredient())
                .filter(known -> known != null && known.getName().equals(tidy)).findFirst()
                .orElseGet(() -> ingredients.createOrGetIngredient(Ingredient.builder().name(name).build(), cook));
    }

    /** One that is there already may be somebody else's by now. */
    private DiaryProduct productOf(DishIngredient line, Long productId, CookpalUser cook) {
        if (productId == null) {
            return null;
        }
        return line.getProduct() != null && line.getProduct().getId().equals(productId) ? line.getProduct()
                : products.findUsable(productId, cook).orElseThrow(ElementNotFound::new);
    }

    /** One that is there already keeps its values, as it was bought back then. */
    private UsedOpenFoodFactsProduct openFoodFactsProductOf(DishIngredient line, IngredientChange change) {
        var known = line.getOpenFoodFactsProduct();
        if (change.openFoodFactsBarcode() == null) {
            var isSame = known != null && change.productId() == null
                    && line.getIngredient().getName().equals(IngredientNames.tidy(change.name()));
            return isSame && change.keepsOpenFoodFacts() ? known : null;
        }
        return known != null && known.getBarcode().equals(change.openFoodFactsBarcode()) ? known
                : openFoodFacts.find(change.openFoodFactsBarcode()).map(OpenFoodFactsProduct::asUsed).orElseThrow(ElementNotFound::new);
    }

    /** The recipe's note is about its own ingredient, and what it says about sizes about the recipe's unit. */
    private static void noteFromRecipe(DishIngredient line, IngredientNeed written) {
        var isWritten = written != null && written.getIngredient().getId().equals(line.getIngredient().getId());
        line.setNote(isWritten ? written.getNote() : "");
        line.setNoteAmount(isWritten && Objects.equals(written.getUnit(), line.getUnit()) ? written.getAmount() : line.getAmount());
    }

    private Optional<CookedDish> lastRemembered(Recipe recipe, CookpalUser user, List<PlanScope> plans) {
        return dishes.findLastRemembered(recipe, user, HomeDishes.householdsOf(plans));
    }

    private CookedDishView view(CookedDish dish) {
        var held = contents.of(dish);
        var written = WrittenLines.of(dish);
        var unbrandedIds = unbranded.among(held.lines().stream().map(LineNutrition::food).filter(Objects::nonNull)
                .map(CatalogueFood::base).toList());
        var remaining = held.lines().iterator();
        var lines = dish.getIngredients().stream().map(line -> {
            var counted = line.isLeftOut() ? null : remaining.next();
            return new CookedDishView.Line(line, writtenOf(dish, line, written), counted,
                    counted != null && isWorthScanning(line, counted, unbrandedIds));
        }).toList();
        var together = held.lines().stream().map(LineNutrition::values).reduce(NutrientAmounts.NONE, NutrientAmounts::plus);
        return new CookedDishView(dish, together, lines);
    }

    private static boolean isWorthScanning(DishIngredient line, LineNutrition counted, Set<Long> unbrandedIds) {
        if (line.usedProduct() != null || counted.status() == LineStatus.EXCLUDED) {
            return false;
        }
        return counted.food() == null || NutritionCalculator.isUncertainLink(line.getIngredient())
                || !unbrandedIds.contains(counted.food().base().getId());
    }

    private CookedDishView.Written writtenOf(CookedDish dish, DishIngredient line, WrittenLines written) {
        var need = written.needOf(line);
        if (need == null) {
            return null;
        }
        var times = dish.timesTheRecipe();
        return new CookedDishView.Written(written.indexOf(line), need, need.getAmount() == null ? null : (float) (need.getAmount() * times),
                grams.gramsOf(need.getAmount(), need.getUnit(), need.getNote(), need.getIngredient()).map(weight -> weight * times).orElse(null));
    }

    private static ApiException invalid(String message) {
        return new ApiException(ApiErrorCode.VALIDATION_FAILED, message);
    }
}
