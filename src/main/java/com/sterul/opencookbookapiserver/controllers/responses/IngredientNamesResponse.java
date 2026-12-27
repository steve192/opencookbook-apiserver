package com.sterul.opencookbookapiserver.controllers.responses;

import java.util.List;

/** @param ingredientIds ingredients that are all the same food */
public record IngredientNamesResponse(List<Long> ingredientIds, List<String> names) {
}
