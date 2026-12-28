package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.controllers.support.DisplayNames;
import com.sterul.opencookbookapiserver.entities.diary.DishState;
import com.sterul.opencookbookapiserver.services.diary.OpenDishService;

/**
 * @param dishId        null while nobody tracked it or filled a plate
 * @param recipeId      null for a dish without a recipe
 * @param title         empty for a dish nobody named
 * @param state         null like the id
 * @param picture       of a dish without a recipe; null where no food is known
 * @param plannedMealId null for a dish nobody planned
 * @param cookedOn      earlier than the day for leftovers
 * @param plate         what somebody else put on your plate
 */
public record OpenDishResponse(Long dishId, Long recipeId, String title, DishState state, FoodPicture picture,
        String plannedMealId, LocalDate cookedOn, Integer servings, Plate plate) {

    /**
     * @param grams     per pot of the dish
     * @param nutrients null while the dish has no weight any more
     */
    public record Plate(String servedBy, List<Float> grams, Nutrients nutrients) {
    }

    public static OpenDishResponse of(OpenDishService.OpenDish open) {
        var dish = open.dish();
        var recipe = open.recipe();
        return new OpenDishResponse(dish == null ? null : dish.getId(), recipe == null ? null : recipe.getId(),
                recipe == null ? dish.getTitle() : recipe.getTitle(), dish == null ? null : dish.getState(),
                FoodPicture.of(open.food()), open.plannedMealId(), open.cookedOn(), open.servings(),
                open.plate() == null ? null : plate(open.plate()));
    }

    private static Plate plate(OpenDishService.WaitingPlate plate) {
        return new Plate(DisplayNames.of(plate.servedBy()), plate.grams(),
                plate.nutrients() == null ? null : Nutrients.of(plate.nutrients()));
    }
}
