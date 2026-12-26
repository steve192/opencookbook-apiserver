package com.sterul.opencookbookapiserver.controllers.ml;

import java.util.Map;

import jakarta.validation.constraints.NotNull;

/** @param blocks the areas somebody said were right, in the shape corrections have */
public record ScanOutcomeRequest(@NotNull Long recipeId, Map<String, Object> blocks) {
}
