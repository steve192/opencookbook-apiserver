package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

/** The most likely first in both. */
public record DiaryFoodSearchResponse(List<FoodOrProductResponse> plainFoods, List<FoodOrProductResponse> products) {
}
