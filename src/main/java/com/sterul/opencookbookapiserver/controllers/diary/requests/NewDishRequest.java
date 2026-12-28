package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.services.diary.CookingService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param recipeId      null to cook without a recipe
 * @param title         only without a recipe; left out where it has no name yet
 * @param likeLastTime  with the changes that were remembered
 * @param plannedMealId the meal of the week plan it is, only without a recipe
 */
public record NewDishRequest(
        Long recipeId,
        @Size(max = 255) String title,
        @NotNull @Min(1) @Max(100) Integer servings,
        @NotNull LocalDate cookedOn,
        Boolean likeLastTime,
        @Size(max = 255) String plannedMealId) {

    public CookingService.NewDish toNewDish() {
        return new CookingService.NewDish(recipeId, title, servings, cookedOn, Boolean.TRUE.equals(likeLastTime), plannedMealId);
    }
}
