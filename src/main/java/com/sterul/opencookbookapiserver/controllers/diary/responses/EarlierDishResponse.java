package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.services.diary.EarlierDishService;

/**
 * @param dishId   null for a recipe somebody only marked as cooked
 * @param recipeId null for a dish without a recipe
 * @param title    empty for a dish nobody named
 * @param picture  of a dish without a recipe; null where no food is known
 */
public record EarlierDishResponse(Long dishId, Long recipeId, String title, LocalDate cookedOn, FoodPicture picture) {

    public static EarlierDishResponse of(EarlierDishService.EarlierDish earlier) {
        var recipe = earlier.recipe();
        return new EarlierDishResponse(earlier.dish() == null ? null : earlier.dish().getId(),
                recipe == null ? null : recipe.getId(), recipe == null ? earlier.dish().getTitle() : recipe.getTitle(),
                earlier.cookedOn(), FoodPicture.of(earlier.food()));
    }
}
