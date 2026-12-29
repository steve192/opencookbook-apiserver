package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.sterul.opencookbookapiserver.services.diary.CookingService;

/**
 * @param current    what somebody is cooking of the recipe that day; null for nothing
 * @param remembered how it was cooked the last time somebody wanted that remembered; null for never
 */
public record RecipeDishesResponse(CookedDishResponse current, CookedDishResponse remembered) {

    public static RecipeDishesResponse of(CookingService.RecipeDishes dishes) {
        return new RecipeDishesResponse(
                dishes.current() == null ? null : CookedDishResponse.of(dishes.current()),
                dishes.remembered() == null ? null : CookedDishResponse.of(dishes.remembered()));
    }
}
