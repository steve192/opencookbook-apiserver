package com.sterul.opencookbookapiserver.controllers.collections;

import java.util.Set;

import jakarta.validation.constraints.NotNull;

public record RecipeCollectionRecipesRequest(@NotNull Set<Long> added, @NotNull Set<Long> removed) {
}
