package com.sterul.opencookbookapiserver.services.collections;

import java.util.Set;

import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;

/**
 * A collection as one reader sees it.
 *
 * @param recipeIds    only recipes the reader can read
 * @param householdIds the reader's households showing it
 */
public record ReadableCollection(RecipeCollection collection, Set<Long> recipeIds, Set<String> householdIds) {
}
