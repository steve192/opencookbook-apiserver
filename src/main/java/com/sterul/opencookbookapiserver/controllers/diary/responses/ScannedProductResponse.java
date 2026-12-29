package com.sterul.opencookbookapiserver.controllers.diary.responses;

/**
 * What a barcode is, from two sources that stay apart; both null where nobody knows.
 *
 * @param own           what people entered here
 * @param openFoodFacts what Open Food Facts says; null too where this server doesn't have it
 */
public record ScannedProductResponse(FoodOrProductResponse own, FoodOrProductResponse openFoodFacts) {
}
