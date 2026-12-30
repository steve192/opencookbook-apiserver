package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

/**
 * The most likely first in each.
 *
 * @param openFoodFacts a list of its own, never mixed with the products people entered here
 */
public record DiaryFoodSearchResponse(List<FoodOrProductResponse> plainFoods, List<FoodOrProductResponse> products,
        List<FoodOrProductResponse> openFoodFacts) {
}
