package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.CookedDishPart;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.ServedPlate;
import com.sterul.opencookbookapiserver.entities.household.HouseholdMembership;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.households.HouseholdMembershipService;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;

/**
 * What was cooked and how heavy it turned out, so everybody eating from a pot can weigh their portion. A household
 * weighs a dish once for all of it.
 */
@Service
@Transactional
public class DishService {

    public static final int MOST_POTS = 3;

    private static final List<Set<Long>> UNDIVIDED = List.of(Set.of());

    private final CookedDishRepository dishes;
    private final HomeDishes homeDishes;
    private final ServedPlateRepository plates;
    private final DiaryEntryRepository entries;
    private final RecipeService recipes;
    private final HouseholdMembershipService memberships;
    private final DishContents contents;
    private final DishPots dishPots;

    public DishService(CookedDishRepository dishes, HomeDishes homeDishes, ServedPlateRepository plates,
            DiaryEntryRepository entries, RecipeService recipes, HouseholdMembershipService memberships,
            DishContents contents, DishPots dishPots) {
        this.dishes = dishes;
        this.homeDishes = homeDishes;
        this.plates = plates;
        this.entries = entries;
        this.recipes = recipes;
        this.memberships = memberships;
        this.contents = contents;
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
        return view(homeDishes.of(recipes.getRecipeFor(recipeId, user), cookedOn, user, plans), user, plans);
    }

    @Transactional(readOnly = true)
    public DishView view(Long dishId, CookpalUser user, List<PlanScope> plans) {
        return view(homeDishes.get(dishId, user, plans), user, plans);
    }

    DishView view(CookedDish dish, CookpalUser user, List<PlanScope> plans) {
        var earlier = homeDishes.ofSameRecipe(dish, user, plans);
        var held = contents.of(dish);
        var division = divisionOf(dish, held.lines(), earlier);
        var lastServings = dish.getRecipe() == null ? null
                : entries.findLastOfRecipe(user.getUserId(), dish.getRecipe().getId(), DiaryUnit.SERVING)
                        .map(DiaryEntry::getAmount).orElse(null);
        return new DishView(dish, held.status(), dishPots.of(dish, division, held.lines(), earlier), lastServings,
                fellowEaters(PlanScope.of(dish), user));
    }

    /** Whoever weighs last is right. */
    public DishView weigh(Long recipeId, LocalDate cookedOn, int servings, List<WeighedPot> pots, CookpalUser user,
            List<PlanScope> plans) {
        return weigh(homeDishes.ofForUpdate(recipeId, cookedOn, user, plans), servings, pots, user, plans);
    }

    public DishView weigh(Long dishId, int servings, List<WeighedPot> pots, CookpalUser user, List<PlanScope> plans) {
        return weigh(homeDishes.getForUpdate(dishId, user, plans), servings, pots, user, plans);
    }

    private DishView weigh(CookedDish dish, int servings, List<WeighedPot> pots, CookpalUser user, List<PlanScope> plans) {
        dish.setServings(servings);
        divide(dish, division(pots, contents.of(dish).lines()));
        for (var index = 0; index < pots.size(); index++) {
            dish.getParts().get(index).setGrams(pots.get(index).grams());
        }
        dishes.saveAndFlush(dish);
        return view(dish, user, plans);
    }

    /** What somebody already has waiting for that day is replaced; an empty plate takes it back. */
    public void serve(Long recipeId, LocalDate cookedOn, LocalDate servedOn, List<Plate> served, CookpalUser user,
            List<PlanScope> plans) {
        serve(homeDishes.ofForUpdate(recipeId, cookedOn, user, plans), servedOn, served, user, plans);
    }

    public void serve(Long dishId, LocalDate servedOn, List<Plate> served, CookpalUser user, List<PlanScope> plans) {
        serve(homeDishes.getForUpdate(dishId, user, plans), servedOn, served, user, plans);
    }

    private void serve(CookedDish dish, LocalDate servedOn, List<Plate> served, CookpalUser user, List<PlanScope> plans) {
        divide(dish, divisionOf(dish, contents.of(dish).lines(), homeDishes.ofSameRecipe(dish, user, plans)));
        fill(dish, servedOn, served, user);
        dishes.save(dish);
    }

    public int forgetPlatesBefore(LocalDate day) {
        return plates.deleteServedBefore(day);
    }

    /** Divided like the last time, as far as the dish still has what was in the pots. */
    private static List<Set<Long>> divisionOf(CookedDish dish, List<LineNutrition> lines, List<CookedDish> earlier) {
        var left = ingredientIdsOf(lines);
        var division = new ArrayList<Set<Long>>(UNDIVIDED);
        Stream.concat(Stream.of(dish), earlier.stream()).map(CookedDish::division).filter(pots -> !pots.isEmpty()).findFirst()
                .orElse(UNDIVIDED).stream()
                .map(pot -> pot.stream().filter(left::contains).collect(Collectors.toUnmodifiableSet()))
                .filter(pot -> !pot.isEmpty())
                .forEach(pot -> {
                    left.removeAll(pot);
                    division.add(pot);
                });
        return left.isEmpty() ? UNDIVIDED : division;
    }

    private static Set<Long> ingredientIdsOf(List<LineNutrition> lines) {
        return lines.stream().map(line -> line.need().getIngredient().getId()).collect(Collectors.toCollection(HashSet::new));
    }

    private static List<Set<Long>> division(List<WeighedPot> pots, List<LineNutrition> lines) {
        var left = ingredientIdsOf(lines);
        var division = new ArrayList<Set<Long>>();
        division.add(Set.of());
        for (var pot : pots.subList(1, pots.size())) {
            if (pot.ingredientIds().isEmpty() || !left.containsAll(pot.ingredientIds())) {
                throw invalid("Every pot after the first names ingredients of the dish no other pot has");
            }
            left.removeAll(pot.ingredientIds());
            division.add(Set.copyOf(pot.ingredientIds()));
        }
        if (left.isEmpty() && division.size() > 1) {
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

    /** Only who keeps a diary: without their consent nothing about what they eat is stored. */
    private List<CookpalUser> fellowEaters(PlanScope scope, CookpalUser user) {
        return scope.household() == null ? List.of()
                : memberships.membersOf(scope.household().getId()).stream().map(HouseholdMembership::getMember)
                        .filter(member -> !member.getUserId().equals(user.getUserId())
                                && Boolean.TRUE.equals(member.getFoodDiary())).toList();
    }

    private static ApiException invalid(String message) {
        return new ApiException(ApiErrorCode.VALIDATION_FAILED, message);
    }
}
