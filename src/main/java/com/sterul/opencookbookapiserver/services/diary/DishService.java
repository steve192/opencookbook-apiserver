package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.WeekplanDayRecipe;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.CookedDishPart;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.ServedPlate;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.household.HouseholdMembership;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.WeekplanService;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;
import com.sterul.opencookbookapiserver.services.households.HouseholdMembershipService;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutritionCalculator;

/**
 * What was cooked and how heavy it turned out, so everybody eating from a pot can weigh their portion. A household
 * weighs a dish once for all of it.
 */
@Service
@Transactional
public class DishService {

    public static final int MOST_POTS = 3;

    private static final int DISHES_LOOKED_AT = 20;
    private static final List<Set<Long>> UNDIVIDED = List.of(Set.of());

    private final CookedDishRepository dishes;
    private final ServedPlateRepository plates;
    private final DiaryEntryRepository entries;
    private final RecipeService recipes;
    private final WeekplanService weekplan;
    private final CookbookAccess cookbookAccess;
    private final HouseholdMembershipService memberships;
    private final NutritionCalculator calculator;
    private final DishPots dishPots;

    public DishService(CookedDishRepository dishes, ServedPlateRepository plates, DiaryEntryRepository entries,
            RecipeService recipes, WeekplanService weekplan, CookbookAccess cookbookAccess,
            HouseholdMembershipService memberships, NutritionCalculator calculator, DishPots dishPots) {
        this.dishes = dishes;
        this.plates = plates;
        this.entries = entries;
        this.recipes = recipes;
        this.weekplan = weekplan;
        this.cookbookAccess = cookbookAccess;
        this.memberships = memberships;
        this.calculator = calculator;
        this.dishPots = dishPots;
    }

    /**
     * @param ingredientIds what the pot holds; ignored for the first, which holds the rest
     * @param grams         null where nobody weighed it
     */
    public record WeighedPot(Set<Long> ingredientIds, Float grams) {
    }

    /** @param grams per pot, in the order of the pots */
    public record Plate(Long memberId, List<Float> grams) {
    }

    /** @param plans every plan the person can see, their own first */
    @Transactional(readOnly = true)
    public DishView view(Long recipeId, LocalDate cookedOn, CookpalUser user, List<PlanScope> plans) {
        var recipe = recipes.getRecipeFor(recipeId, user);
        return view(recipe, cookedOn, stored(recipe, cookedOn, user, plans), user, plans);
    }

    DishView view(CookedDish dish, CookpalUser user, List<PlanScope> plans) {
        return view(dish.getRecipe(), dish.getCookedOn(), Optional.of(dish), user, plans);
    }

    private DishView view(Recipe recipe, LocalDate cookedOn, Optional<CookedDish> stored, CookpalUser user,
            List<PlanScope> plans) {
        var earlier = earlier(recipe, user, plans);
        var servings = stored.map(CookedDish::getServings).orElseGet(() -> plannedServings(recipe, cookedOn, plans));
        var division = divisionOf(recipe, stored, earlier);
        var nutrition = calculator.calculate(recipe);
        var pots = dishPots.of(division, nutrition.lines(), (double) servings / recipe.writtenServings(), servings,
                stored.filter(dish -> dish.isDividedLike(division)).orElse(null), earlier);
        var lastServings = entries.findLastOfRecipe(user.getUserId(), recipe.getId(), DiaryUnit.SERVING)
                .map(DiaryEntry::getAmount).orElse(null);
        return new DishView(recipe, cookedOn, servings, nutrition.status(), pots, lastServings,
                fellowEaters(stored.map(PlanScope::of).orElseGet(() -> scopeFor(recipe, cookedOn, plans)), user));
    }

    /** Whoever weighs last is right. */
    public DishView weigh(Long recipeId, LocalDate cookedOn, int servings, List<WeighedPot> pots, CookpalUser user,
            List<PlanScope> plans) {
        var dish = dishToChange(recipeId, cookedOn, user, plans);
        dish.setServings(servings);
        divide(dish, division(pots, dish.getRecipe()));
        for (var index = 0; index < pots.size(); index++) {
            dish.getParts().get(index).setGrams(pots.get(index).grams());
        }
        dishes.saveAndFlush(dish);
        return view(dish, user, plans);
    }

    /** What somebody already has waiting for that day is replaced; an empty plate takes it back. */
    public void serve(Long recipeId, LocalDate cookedOn, LocalDate servedOn, List<Plate> served, CookpalUser user,
            List<PlanScope> plans) {
        var dish = dishToChange(recipeId, cookedOn, user, plans);
        fill(dish, servedOn, served, user);
        dishes.save(dish);
    }

    public int forgetPlatesBefore(LocalDate day) {
        return plates.deleteServedBefore(day);
    }

    /** As it is stored, or new; divided like the recipe is now. */
    private CookedDish dishToChange(Long recipeId, LocalDate cookedOn, CookpalUser user, List<PlanScope> plans) {
        recipes.getRecipeFor(recipeId, user);
        // Two members at once would otherwise both store the first dish of the day.
        var recipe = recipes.getRecipeForUpdate(recipeId);
        var stored = stored(recipe, cookedOn, user, plans);
        var dish = stored.orElseGet(() -> newDish(recipe, cookedOn, plannedServings(recipe, cookedOn, plans),
                scopeFor(recipe, cookedOn, plans)));
        divide(dish, divisionOf(recipe, stored, earlier(recipe, user, plans)));
        return dish;
    }

    /** Divided like the last time, as far as the recipe still has what was in the pots. */
    private static List<Set<Long>> divisionOf(Recipe recipe, Optional<CookedDish> stored, List<CookedDish> earlier) {
        var left = ingredientIdsOf(recipe);
        var division = new ArrayList<Set<Long>>(UNDIVIDED);
        stored.or(() -> earlier.stream().findFirst()).map(CookedDish::division).orElse(UNDIVIDED).stream()
                .map(pot -> pot.stream().filter(left::contains).collect(Collectors.toUnmodifiableSet()))
                .filter(pot -> !pot.isEmpty())
                .forEach(pot -> {
                    left.removeAll(pot);
                    division.add(pot);
                });
        return left.isEmpty() ? UNDIVIDED : division;
    }

    private static Set<Long> ingredientIdsOf(Recipe recipe) {
        return recipe.getNeededIngredients().stream().map(need -> need.getIngredient().getId())
                .collect(Collectors.toCollection(HashSet::new));
    }

    private static List<Set<Long>> division(List<WeighedPot> pots, Recipe recipe) {
        var left = ingredientIdsOf(recipe);
        var division = new ArrayList<Set<Long>>();
        division.add(Set.of());
        for (var pot : pots.subList(1, pots.size())) {
            if (pot.ingredientIds().isEmpty() || !left.containsAll(pot.ingredientIds())) {
                throw invalid("Every pot after the first names ingredients of the recipe no other pot has");
            }
            left.removeAll(pot.ingredientIds());
            division.add(Set.copyOf(pot.ingredientIds()));
        }
        if (left.isEmpty()) {
            throw invalid("The first pot has nothing left in it");
        }
        return division;
    }

    /** Pots that stay as they are keep the plates of other days. */
    private static void divide(CookedDish dish, List<Set<Long>> division) {
        if (dish.isDividedLike(division)) {
            return;
        }
        dish.getParts().clear();
        for (var ingredientIds : division) {
            var part = new CookedDishPart();
            part.setDish(dish);
            part.setPosition(dish.getParts().size());
            part.getIngredientIds().addAll(ingredientIds);
            dish.getParts().add(part);
        }
    }

    private void fill(CookedDish dish, LocalDate servedOn, List<Plate> served, CookpalUser servedBy) {
        var eaters = fellowEaters(PlanScope.of(dish), servedBy).stream()
                .collect(Collectors.toMap(CookpalUser::getUserId, Function.identity()));
        for (var index = 0; index < dish.getParts().size(); index++) {
            var part = dish.getParts().get(index);
            var onPlates = 0f;
            for (var plate : served) {
                var eater = eaters.get(plate.memberId());
                if (eater == null || plate.grams().size() != dish.getParts().size()) {
                    throw invalid("A plate is for another member with a diary and says how much it holds of each pot");
                }
                putOnPlate(part, eater, servedBy, servedOn, plate.grams().get(index));
                onPlates += plate.grams().get(index);
            }
            if (part.getGrams() != null && onPlates > part.getGrams()) {
                throw invalid("The plates hold more than the dish weighs");
            }
        }
    }

    private static void putOnPlate(CookedDishPart part, CookpalUser eater, CookpalUser servedBy, LocalDate servedOn, float grams) {
        var known = part.getPlates().stream()
                .filter(plate -> plate.getMember().getUserId().equals(eater.getUserId()) && plate.getServedOn().equals(servedOn)).findFirst();
        if (grams == 0) {
            known.ifPresent(part.getPlates()::remove);
            return;
        }
        var plate = known.orElseGet(() -> {
            var added = ServedPlate.builder().part(part).member(eater).servedOn(servedOn).build();
            part.getPlates().add(added);
            return added;
        });
        plate.setServedBy(servedBy);
        plate.setGrams(grams);
    }

    private static CookedDish newDish(Recipe recipe, LocalDate cookedOn, int servings, PlanScope scope) {
        var dish = new CookedDish();
        scope.assignTo(dish);
        dish.setRecipe(recipe);
        dish.setCookedOn(cookedOn);
        dish.setServings(servings);
        return dish;
    }

    /** Whose dish it is: the plan's it was planned in, or else the first household's that can open the recipe. */
    private PlanScope scopeFor(Recipe recipe, LocalDate cookedOn, List<PlanScope> plans) {
        return plans.stream().filter(plan -> !plannedIn(plan, recipe, cookedOn).isEmpty()).findFirst()
                .or(() -> plans.stream().filter(plan -> plan.household() != null
                        && cookbookAccess.plannableOwnerIds(plan).contains(recipe.getOwner().getUserId())).findFirst())
                .orElseGet(plans::getFirst);
    }

    private int plannedServings(Recipe recipe, LocalDate cookedOn, List<PlanScope> plans) {
        return plans.stream().flatMap(plan -> plannedIn(plan, recipe, cookedOn).stream())
                .map(WeekplanDayRecipe::getServings).findFirst().orElse(recipe.writtenServings());
    }

    /** Leftovers were cooked on another day. */
    private List<WeekplanDayRecipe> plannedIn(PlanScope plan, Recipe recipe, LocalDate day) {
        return weekplan.getWeekplanDaysBetweenTime(day, day, plan).stream()
                .flatMap(planned -> planned.getRecipes().stream())
                .filter(meal -> meal.getRecipe() != null && meal.getRecipe().getId().equals(recipe.getId())
                        && meal.getLeftoverOf() == null)
                .toList();
    }

    /** Only who keeps a diary: without their consent nothing about what they eat is stored. */
    private List<CookpalUser> fellowEaters(PlanScope scope, CookpalUser user) {
        return scope.household() == null ? List.of()
                : memberships.membersOf(scope.household().getId()).stream().map(HouseholdMembership::getMember)
                        .filter(member -> !member.getUserId().equals(user.getUserId())
                                && Boolean.TRUE.equals(member.getFoodDiary())).toList();
    }

    private Optional<CookedDish> stored(Recipe recipe, LocalDate cookedOn, CookpalUser user, List<PlanScope> plans) {
        return dishes.findOn(recipe, cookedOn, user, householdsOf(plans));
    }

    /** The latest first, one of the day itself included. */
    private List<CookedDish> earlier(Recipe recipe, CookpalUser user, List<PlanScope> plans) {
        return dishes.findOf(recipe, user, householdsOf(plans), Limit.of(DISHES_LOOKED_AT));
    }

    private static List<Household> householdsOf(List<PlanScope> plans) {
        return plans.stream().map(PlanScope::household).filter(Objects::nonNull).toList();
    }

    private static ApiException invalid(String message) {
        return new ApiException(ApiErrorCode.VALIDATION_FAILED, message);
    }
}
