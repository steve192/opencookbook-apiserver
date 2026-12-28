package com.sterul.opencookbookapiserver.controllers.diary.requests;

import com.sterul.opencookbookapiserver.services.diary.CookingService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * What is left out stays as it is, so two people changing a dish don't undo each other.
 *
 * @param title        only counts without a recipe
 * @param remembered   for the next time
 * @param notEatingYet offers it every day until somebody eats from it
 */
public record DishChangeRequest(
        @Size(max = 255) String title,
        @Min(1) @Max(100) Integer servings,
        Boolean remembered,
        Boolean notEatingYet) {

    public CookingService.DishChange toChange() {
        return new CookingService.DishChange(title, servings, remembered, Boolean.TRUE.equals(notEatingYet));
    }
}
