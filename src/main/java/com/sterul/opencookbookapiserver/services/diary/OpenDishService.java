package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.WeekplanDayRecipe;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.ServedPlate;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.CookedRecipeService;
import com.sterul.opencookbookapiserver.services.WeekplanService;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;

/** What there is to add to a diary on a day, before anybody has to search for it. */
@Service
@Transactional(readOnly = true)
public class OpenDishService {

    /** For so long food is eaten from the same dish; the app looks back as far. */
    private static final int DAYS_OFFERED = 3;

    private final DishService dishes;
    private final HomeDishes homeDishes;
    private final DishContents contents;
    private final CookedDishRepository cookedDishes;
    private final ServedPlateRepository plates;
    private final WeekplanService weekplan;
    private final CookedRecipeService cookedRecipes;

    public OpenDishService(DishService dishes, HomeDishes homeDishes, DishContents contents,
            CookedDishRepository cookedDishes, ServedPlateRepository plates, WeekplanService weekplan, CookedRecipeService cookedRecipes) {
        this.dishes = dishes;
        this.homeDishes = homeDishes;
        this.contents = contents;
        this.cookedDishes = cookedDishes;
        this.plates = plates;
        this.weekplan = weekplan;
        this.cookedRecipes = cookedRecipes;
    }

    /**
     * Something to add on a day: planned, cooked by somebody of the household, or already on this person's plate.
     *
     * @param dish   null while nobody tracked it or filled a plate
     * @param recipe null for a dish without one
     * @param food   for a picture of a dish without a recipe; null where no food is known
     */
    public record OpenDish(CookedDish dish, Recipe recipe, CatalogueFood food, String plannedMealId, LocalDate cookedOn, Integer servings,
            WaitingPlate plate) {
    }

    /** @param nutrients null while the dish has no weight any more */
    public record WaitingPlate(CookpalUser servedBy, List<Float> grams, NutrientAmounts nutrients) {
    }

    /** @param plans every plan the person can see, their own first */
    public List<OpenDish> openOn(LocalDate day, CookpalUser user, List<PlanScope> plans) {
        var waiting = waitingDishes(day, user, plans);
        var open = new ArrayList<OpenDish>();
        for (var plan : plans) {
            weekplan.getWeekplanDaysBetweenTime(day, day, plan).stream()
                    .flatMap(planned -> planned.getRecipes().stream())
                    .filter(weekplan.shownIn(plan))
                    .filter(meal -> !meal.isSimpleRecipe())
                    .forEach(meal -> open.add(plannedDish(meal, day, waiting)));
        }
        cookedRecipes.cookedOn(day, user).stream()
                .filter(recipe -> open.stream().noneMatch(dish -> dish.recipe().getId().equals(recipe.getId())))
                .forEach(recipe -> open.add(openDish(waiting.take(recipe, day), recipe, null, day, null)));
        waiting.left().forEach(dish -> open.add(openDish(dish, dish.dish().getRecipe(), dish.dish().getPlannedMealId(),
                dish.dish().getCookedOn(), null)));
        return open;
    }

    private OpenDish plannedDish(WeekplanDayRecipe meal, LocalDate day, WaitingDishes waiting) {
        var cookedOn = meal.getLeftoverOf() == null ? day : meal.getLeftoverOf();
        return openDish(waiting.take(meal.getRecipe(), cookedOn), meal.getRecipe(), meal.getId(), cookedOn, meal.getServings());
    }

    private OpenDish openDish(WaitingDish waiting, Recipe recipe, String plannedMealId, LocalDate cookedOn,
            Integer servings) {
        return waiting == null ? new OpenDish(null, recipe, null, plannedMealId, cookedOn, servings, null)
                : new OpenDish(waiting.dish(), recipe, contents.mainFood(waiting.dish()).orElse(null), plannedMealId, cookedOn,
                        servings, waiting.plate());
    }

    /** @param plate null where nobody filled one */
    private record WaitingDish(CookedDish dish, WaitingPlate plate) {
    }

    private record WaitingDishes(List<WaitingDish> left) {

        /** Null without one. */
        WaitingDish take(Recipe recipe, LocalDate cookedOn) {
            var found = left.stream().filter(waiting -> waiting.dish().getRecipe() != null
                    && waiting.dish().getRecipe().getId().equals(recipe.getId())
                    && waiting.dish().getCookedOn().equals(cookedOn)).findFirst();
            found.ifPresent(left::remove);
            return found.orElse(null);
        }
    }

    /** Tracked while cooking, or on this person's plate. */
    private WaitingDishes waitingDishes(LocalDate day, CookpalUser user, List<PlanScope> plans) {
        var served = plates.findServedTo(user, day).stream()
                .collect(Collectors.groupingBy(plate -> plate.getPart().getDish(), LinkedHashMap::new, Collectors.toList()));
        var tracked = cookedDishes.findTracked(day.minusDays(DAYS_OFFERED), day, user, HomeDishes.householdsOf(plans));
        var waiting = new ArrayList<WaitingDish>();
        Stream.concat(tracked.stream(), served.keySet().stream()).distinct()
                .filter(dish -> homeDishes.isVisible(dish, user, plans))
                .forEach(dish -> waiting.add(new WaitingDish(dish, served.containsKey(dish)
                        ? waitingPlate(dish, served.get(dish), dishes.view(dish, user, plans)) : null)));
        return new WaitingDishes(waiting);
    }

    private static WaitingPlate waitingPlate(CookedDish dish, List<ServedPlate> served, DishView view) {
        var grams = dish.getParts().stream()
                .map(part -> served.stream().filter(plate -> plate.getPart().equals(part)).findFirst()
                        .map(ServedPlate::getGrams).orElse(0f))
                .toList();
        // The recipe lost what a pot of its own held.
        if (view.pots().size() != grams.size()) {
            return new WaitingPlate(served.getFirst().getServedBy(), grams, null);
        }
        var nutrients = NutrientAmounts.NONE;
        for (var index = 0; index < grams.size(); index++) {
            if (grams.get(index) > 0) {
                var part = view.pots().get(index).in(grams.get(index));
                nutrients = nutrients == null || part.isEmpty() ? null : nutrients.plus(part.get());
            }
        }
        return new WaitingPlate(served.getFirst().getServedBy(), grams, nutrients);
    }
}
