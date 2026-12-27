package com.sterul.opencookbookapiserver.repositories.projections;

public record RecipeInCollection(Long recipeId, Long collectionId, String collectionTitle) {
}
