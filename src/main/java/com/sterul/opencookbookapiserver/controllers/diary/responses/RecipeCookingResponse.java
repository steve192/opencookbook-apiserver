package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.sterul.opencookbookapiserver.services.diary.CookingService;

/**
 * @param current    what is tracked of the recipe that day already; null for nothing
 * @param remembered how it was cooked the last time somebody wanted that remembered; null for never
 */
public record RecipeCookingResponse(CookingResponse current, CookingResponse remembered) {

    public static RecipeCookingResponse of(CookingService.RecipeCooking cooking) {
        return new RecipeCookingResponse(
                cooking.current() == null ? null : CookingResponse.of(cooking.current()),
                cooking.remembered() == null ? null : CookingResponse.of(cooking.remembered()));
    }
}
