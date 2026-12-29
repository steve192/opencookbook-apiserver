package com.sterul.opencookbookapiserver.controllers.diary.requests;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.services.diary.Barcode;
import com.sterul.opencookbookapiserver.services.diary.CookingService;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * @param name        of the ingredient, which is created where the cook has none of that name
 * @param diaryFoodId the product that is used; left out for the ingredient's average values
 * @param openFoodFactsBarcode or the one of Open Food Facts that is used
 * @param step        the step it is added in, from 0
 */
public record DishIngredientRequest(
        @NotBlank @Size(max = 255) String name,
        @PositiveOrZero @Max(100_000) Float amount,
        @Size(max = 255) String unit,
        Long diaryFoodId,
        @Pattern(regexp = Barcode.STORED) String openFoodFactsBarcode,
        @PositiveOrZero Integer step,
        Boolean leftOut) {

    @AssertTrue
    @JsonIgnore
    public boolean isOneProductAtMost() {
        return diaryFoodId == null || openFoodFactsBarcode == null;
    }

    public CookingService.IngredientChange toChange(boolean keepsOpenFoodFacts) {
        return new CookingService.IngredientChange(name, amount, unit, diaryFoodId, openFoodFactsBarcode,
                keepsOpenFoodFacts, step, Boolean.TRUE.equals(leftOut));
    }
}
