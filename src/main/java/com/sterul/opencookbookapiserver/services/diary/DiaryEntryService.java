package com.sterul.opencookbookapiserver.services.diary;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongFunction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.DishState;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryTargetRepository;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsProduct;

/** What somebody ate. Nobody but them reads it: not their household, not an administrator. */
@Service
@Transactional
public class DiaryEntryService {

    /** Long enough to know somebody's habits, short enough to forget last season's. */
    private static final Period HABITS = Period.ofWeeks(8);
    private static final int OFTEN_LIMIT = 30;
    private static final Period LAST_AMOUNTS = Period.ofYears(1);

    private final DiaryEntryRepository entries;
    private final DiaryTargetRepository targets;
    private final DiaryProductService products;
    private final CatalogueFoodRepository catalogue;
    private final RecipeService recipes;
    private final ServedPlateRepository plates;
    private final CookedDishRepository dishes;
    private final HomeDishes homeDishes;
    private final DishContents contents;
    private final Clock clock;

    public DiaryEntryService(DiaryEntryRepository entries, DiaryTargetRepository targets, DiaryProductService products,
            CatalogueFoodRepository catalogue, RecipeService recipes, ServedPlateRepository plates,
            CookedDishRepository dishes, HomeDishes homeDishes, DishContents contents, Clock clock) {
        this.entries = entries;
        this.targets = targets;
        this.products = products;
        this.catalogue = catalogue;
        this.recipes = recipes;
        this.plates = plates;
        this.dishes = dishes;
        this.homeDishes = homeDishes;
        this.contents = contents;
        this.clock = clock;
    }

    /**
     * What the app knows about an entry; the ids name where it came from.
     *
     * @param keepsCount for an app that can't count: the entry keeps its count as long as the amount stays the same
     */
    public record Eaten(LocalDate day, DiaryMeal meal, String name, Float amount, DiaryUnit unit,
            Float count, PortionKind countedAs, boolean keepsCount, NutrientValues nutrients, Long recipeId, Long catalogueFoodId,
            Long productId, String openFoodFactsBarcode, String plannedMealId, Long dishId) {
    }

    /** @param times how often in the last weeks */
    public record Habit(DiaryEntry last, long times) {
    }

    @Transactional(readOnly = true)
    public List<DiaryEntry> between(LocalDate from, LocalDate to, CookpalUser user) {
        return entries.findBetween(user.getUserId(), from, to);
    }

    @Transactional(readOnly = true)
    public List<DiaryEntry> all(CookpalUser user) {
        return entries.findAllByUserIdOrderByEatenOnAscCreatedOnAsc(user.getUserId());
    }

    /**
     * An entry may arrive days after it was made offline, so what it came from can be gone by then. It is kept all
     * the same, as it was eaten.
     *
     * @param plans every plan the person can see, their own first
     */
    public DiaryEntry save(String id, Eaten eaten, CookpalUser user, List<PlanScope> plans) {
        var known = entries.findById(id);
        var entry = known.orElseGet(() -> newEntry(id, user));
        requireOwn(entry, user);
        entry.setEatenOn(eaten.day());
        entry.setMeal(eaten.meal());
        entry.setName(eaten.name().strip());
        if (!eaten.keepsCount() || !isSameAmount(entry, eaten)) {
            entry.setCount(eaten.count());
            entry.setCountedAs(eaten.countedAs());
        }
        entry.setAmount(eaten.amount());
        entry.setUnit(eaten.unit());
        entry.setNutrients(eaten.nutrients());
        entry.setRecipe(find(eaten.recipeId(), recipeId -> recipes.findRecipeFor(recipeId, user)));
        entry.setCatalogueFood(find(eaten.catalogueFoodId(), catalogue::findById));
        entry.setProduct(find(eaten.productId(), productId -> products.findUsable(productId, user)));
        entry.setOpenFoodFactsBarcode(eaten.openFoodFactsBarcode());
        entry.setPlannedMealId(eaten.plannedMealId());
        if (eaten.dishId() != null) {
            entry.setDish(homeDishes.find(eaten.dishId(), user, plans).orElse(null));
        }
        if (known.isEmpty()) {
            takeFromDish(entry, user, plans);
        }
        return entries.save(entry);
    }

    /** The dish is no longer waiting to be eaten, and a plate somebody filled is taken. */
    private void takeFromDish(DiaryEntry entry, CookpalUser eater, List<PlanScope> plans) {
        if (entry.getDish() != null) {
            entry.getDish().eatenFrom(entry.getEatenOn());
            plates.deleteServedFrom(entry.getDish(), eater, entry.getEatenOn());
        } else if (entry.getRecipe() != null) {
            // Not every entry says which dish it was.
            dishes.findTracked(entry.getEatenOn(), entry.getEatenOn(), eater, HomeDishes.householdsOf(plans)).stream()
                    .filter(dish -> dish.getState() == DishState.KEPT && dish.getRecipe() != null
                            && dish.getRecipe().getId().equals(entry.getRecipe().getId()))
                    .findFirst().ifPresent(dish -> dish.eatenFrom(entry.getEatenOn()));
            plates.deleteServedTo(eater, entry.getEatenOn(), entry.getRecipe());
        }
    }

    /** What an entry can show a picture of; null for a recipe, whose photo the app has, and for just calories. */
    @Transactional(readOnly = true)
    public CatalogueFood pictured(DiaryEntry entry) {
        if (entry.getProduct() != null) {
            return entry.getProduct().getCatalogueFood();
        }
        return entry.getDish() == null ? entry.getCatalogueFood() : contents.mainFood(entry.getDish()).orElse(null);
    }

    public void delete(String id, CookpalUser user) {
        entries.findById(id).ifPresent(entry -> {
            requireOwn(entry, user);
            entries.delete(entry);
        });
    }

    /** What somebody often has, the most frequent first, as they had it last. */
    @Transactional(readOnly = true)
    public List<Habit> often(LocalDate today, CookpalUser user) {
        return DiarySource.group(entries.findBetween(user.getUserId(), today.minus(HABITS), today)).stream()
                .map(same -> new Habit(same.getLast(), same.size()))
                .sorted(Comparator.comparingLong(Habit::times).reversed())
                .limit(OFTEN_LIMIT)
                .toList();
    }

    /** To offer the same amount again. */
    @Transactional(readOnly = true)
    public LastAmounts lastAmounts(Collection<CatalogueFood> foods, Collection<DiaryProduct> ofProducts,
            Collection<OpenFoodFactsProduct> ofOpenFoodFacts, CookpalUser user) {
        return eatenLately(foods, ofProducts, ofOpenFoodFacts, user);
    }

    @Transactional(readOnly = true)
    public Float lastAmount(DiaryProduct product, CookpalUser user) {
        return eatenLately(List.of(), List.of(product), List.of(), user).of(product);
    }

    @Transactional(readOnly = true)
    public Float lastAmount(OpenFoodFactsProduct product, CookpalUser user) {
        return eatenLately(List.of(), List.of(), List.of(product), user).of(product);
    }

    private LastAmounts eatenLately(Collection<CatalogueFood> foods, Collection<DiaryProduct> ofProducts,
            Collection<OpenFoodFactsProduct> ofOpenFoodFacts, CookpalUser user) {
        return new LastAmounts(entries.findEaten(user.getUserId(), LocalDate.now(clock).minus(LAST_AMOUNTS),
                foods.stream().map(CatalogueFood::getId).toList(),
                ofProducts.stream().map(DiaryProduct::getId).toList(),
                ofProducts.stream().map(DiaryProduct::getGtin).filter(Objects::nonNull).toList(),
                ofOpenFoodFacts.stream().map(OpenFoodFactsProduct::barcode).toList()));
    }

    /**
     * Entries, targets and what only they cooked without a recipe. What others may use stays: products somebody entered
     * and what the household cooked.
     */
    public void deleteDiary(CookpalUser user) {
        entries.deleteAllOf(user.getUserId());
        targets.deleteAllByUserId(user.getUserId());
        dishes.deleteAllWithoutRecipeOf(user);
    }

    private static DiaryEntry newEntry(String id, CookpalUser user) {
        var entry = new DiaryEntry();
        entry.setId(id);
        entry.setUserId(user.getUserId());
        return entry;
    }

    private static void requireOwn(DiaryEntry entry, CookpalUser user) {
        if (!entry.getUserId().equals(user.getUserId())) {
            throw new ElementNotFound();
        }
    }

    private static boolean isSameAmount(DiaryEntry entry, Eaten eaten) {
        return Objects.equals(entry.getAmount(), eaten.amount()) && entry.getUnit() == eaten.unit();
    }

    private static <T> T find(Long id, LongFunction<Optional<T>> finder) {
        return id == null ? null : finder.apply(id).orElse(null);
    }
}
