package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;

/**
 * @param count   how many of what countedAs says the amount is; null for something weighed
 * @param picture null for a recipe, whose photo the app has, and for just calories
 */
public record DiaryEntryResponse(String id, LocalDate day, DiaryMeal meal, String name, Float amount, DiaryUnit unit,
        Float count, PortionKind countedAs, Nutrients nutrients, Long recipeId, Long catalogueFoodId, Long diaryFoodId, String openFoodFactsBarcode, String plannedMealId,
        Long dishId, FoodPicture picture) {

    /** @param pictured null where there is no food to show */
    public static DiaryEntryResponse of(DiaryEntry entry, CatalogueFood pictured) {
        return new DiaryEntryResponse(entry.getId(), entry.getEatenOn(), entry.getMeal(), entry.getName(),
                entry.getAmount(), entry.getUnit(), entry.getCount(), entry.getCountedAs(), Nutrients.of(entry.getNutrients()),
                entry.getRecipe() == null ? null : entry.getRecipe().getId(),
                entry.getCatalogueFood() == null ? null : entry.getCatalogueFood().getId(),
                entry.getProduct() == null ? null : entry.getProduct().getId(), entry.getOpenFoodFactsBarcode(), entry.getPlannedMealId(),
                entry.getDish() == null ? null : entry.getDish().getId(), FoodPicture.of(pictured));
    }
}
