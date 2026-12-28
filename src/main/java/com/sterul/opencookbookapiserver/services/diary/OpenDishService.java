package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.WeekplanDayRecipe;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.ServedPlate;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.ServedPlateRepository;
import com.sterul.opencookbookapiserver.services.CookedRecipeService;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.WeekplanService;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;

/** What there is to add to a diary on a day, before anybody has to search for it. */
@Service
@Transactional(readOnly = true)
public class OpenDishService {

    private final DishService dishes;
    private final ServedPlateRepository plates;
    private final RecipeService recipes;
    private final WeekplanService weekplan;
    private final CookedRecipeService cookedRecipes;

    public OpenDishService(DishService dishes, ServedPlateRepository plates, RecipeService recipes,
            WeekplanService weekplan, CookedRecipeService cookedRecipes) {
        this.dishes = dishes;
        this.plates = plates;
        this.recipes = recipes;
        this.weekplan = weekplan;
        this.cookedRecipes = cookedRecipes;
    }

    /** Something to add on a day: planned, cooked by somebody of the household, or already on this person's plate. */
    public record OpenDish(Recipe recipe, String title, String plannedMealId, LocalDate cookedOn, Integer servings,
            WaitingPlate plate) {
    }

    /** @param nutrients null while the dish has no weight any more */
    public record WaitingPlate(CookpalUser servedBy, List<Float> grams, NutrientAmounts nutrients) {
    }

    /** @param plans every plan the person can see, their own first */
    public List<OpenDish> openOn(LocalDate day, CookpalUser user, List<PlanScope> plans) {
        var waiting = waitingPlates(day, user, plans);
        var open = new ArrayList<OpenDish>();
        for (var plan : plans) {
            weekplan.getWeekplanDaysBetweenTime(day, day, plan).stream()
                    .flatMap(planned -> planned.getRecipes().stream())
                    .filter(weekplan.shownIn(plan))
                    .forEach(meal -> open.add(plannedDish(meal, day, waiting)));
        }
        cookedRecipes.cookedOn(day, user).stream()
                .filter(recipe -> open.stream().noneMatch(dish -> isOf(recipe, dish)))
                .forEach(recipe -> open.add(new OpenDish(recipe, recipe.getTitle(), null, day, null, waiting.remove(new Dish(recipe.getId(), day)))));
        waiting.forEach((dish, plate) -> recipes.findRecipeFor(dish.recipeId(), user)
                .ifPresent(recipe -> open.add(new OpenDish(recipe, recipe.getTitle(), null, dish.cookedOn(), null, plate))));
        return open;
    }

    private static boolean isOf(Recipe recipe, OpenDish dish) {
        return dish.recipe() != null && dish.recipe().getId().equals(recipe.getId());
    }

    private static OpenDish plannedDish(WeekplanDayRecipe meal, LocalDate day, Map<Dish, WaitingPlate> waiting) {
        if (meal.isSimpleRecipe()) {
            return new OpenDish(null, meal.getSimpleRecipeText(), meal.getId(), day, null, null);
        }
        var cookedOn = meal.getLeftoverOf() == null ? day : meal.getLeftoverOf();
        return new OpenDish(meal.getRecipe(), meal.getRecipe().getTitle(), meal.getId(), cookedOn, meal.getServings(),
                waiting.remove(new Dish(meal.getRecipe().getId(), cookedOn)));
    }

    /** A recipe as it was cooked on a day. */
    private record Dish(Long recipeId, LocalDate cookedOn) {
    }

    /** Of recipes this person can open. */
    private Map<Dish, WaitingPlate> waitingPlates(LocalDate day, CookpalUser user, List<PlanScope> plans) {
        var byDish = plates.findServedTo(user, day).stream()
                .collect(Collectors.groupingBy(plate -> plate.getPart().getDish(), LinkedHashMap::new, Collectors.toList()));
        var waiting = new LinkedHashMap<Dish, WaitingPlate>();
        byDish.forEach((dish, served) -> recipes.findRecipeFor(dish.getRecipe().getId(), user)
                .ifPresent(recipe -> waiting.put(new Dish(recipe.getId(), dish.getCookedOn()), waitingPlate(dish, served, dishes.view(dish, user, plans)))));
        return waiting;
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
