package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;

/** @param picture null for a recipe, whose photo the app has, and for just calories */
public record DiaryEntryResponse(String id, LocalDate day, DiaryMeal meal, String name, Float amount, DiaryUnit unit,
        Nutrients nutrients, Long recipeId, Long catalogueFoodId, Long diaryFoodId, String plannedMealId,
        FoodPicture picture) {

    public static DiaryEntryResponse of(DiaryEntry entry) {
        var product = entry.getDiaryFood();
        var food = product == null ? entry.getCatalogueFood() : product.getCatalogueFood();
        return new DiaryEntryResponse(entry.getId(), entry.getEatenOn(), entry.getMeal(), entry.getName(),
                entry.getAmount(), entry.getUnit(), Nutrients.of(entry.getNutrients()),
                entry.getRecipe() == null ? null : entry.getRecipe().getId(),
                entry.getCatalogueFood() == null ? null : entry.getCatalogueFood().getId(),
                product == null ? null : product.getId(), entry.getPlannedMealId(), FoodPicture.of(food));
    }
}
