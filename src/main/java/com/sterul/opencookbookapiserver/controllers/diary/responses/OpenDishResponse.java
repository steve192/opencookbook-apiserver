package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.controllers.support.DisplayNames;
import com.sterul.opencookbookapiserver.services.diary.OpenDishService;

/**
 * @param recipeId      null for a meal that is only a text
 * @param plannedMealId null for a dish nobody planned
 * @param cookedOn      earlier than the day for leftovers
 * @param plate         what somebody else put on your plate
 */
public record OpenDishResponse(Long recipeId, String title, String plannedMealId, LocalDate cookedOn, Integer servings,
        Plate plate) {

    /**
     * @param grams     per pot of the dish
     * @param nutrients null while the dish has no weight any more
     */
    public record Plate(String servedBy, List<Float> grams, Nutrients nutrients) {
    }

    public static OpenDishResponse of(OpenDishService.OpenDish dish) {
        return new OpenDishResponse(dish.recipe() == null ? null : dish.recipe().getId(), dish.title(),
                dish.plannedMealId(), dish.cookedOn(), dish.servings(), dish.plate() == null ? null : plate(dish.plate()));
    }

    private static Plate plate(OpenDishService.WaitingPlate plate) {
        return new Plate(DisplayNames.of(plate.servedBy()), plate.grams(),
                plate.nutrients() == null ? null : Nutrients.of(plate.nutrients()));
    }
}
