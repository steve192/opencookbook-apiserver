package com.sterul.opencookbookapiserver.controllers.diary.requests;

import com.sterul.opencookbookapiserver.services.diary.CookingService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * @param name        of the ingredient, which is created where the cook has none of that name
 * @param diaryFoodId the product that is used; left out for the ingredient's average values
 * @param step        the step it is added in, from 0
 */
public record DishIngredientRequest(
        @NotBlank @Size(max = 255) String name,
        @PositiveOrZero @Max(100_000) Float amount,
        @Size(max = 255) String unit,
        Long diaryFoodId,
        @PositiveOrZero Integer step,
        Boolean leftOut) {

    public CookingService.IngredientChange toChange() {
        return new CookingService.IngredientChange(name, amount, unit, diaryFoodId, step, Boolean.TRUE.equals(leftOut));
    }
}
