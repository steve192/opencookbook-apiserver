package com.sterul.opencookbookapiserver.controllers.collections;

import java.util.Set;

import com.sterul.opencookbookapiserver.controllers.support.DisplayNames;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.CollectionRule;
import com.sterul.opencookbookapiserver.services.collections.ReadableCollection;

/**
 * @param rule                 null for a collection filled by hand
 * @param recipeIds            those the reader can read; empty with a rule
 * @param mine                 whether the reader may change it
 * @param ownerDisplayName     null for the reader's own
 * @param householdIds         the reader's households showing it
 * @param hiddenInHouseholdIds null unless it is the reader's own
 */
public record RecipeCollectionResponse(Long id, String title, boolean onStartPage, CollectionRule rule,
        Set<Long> recipeIds, boolean mine, String ownerDisplayName, Set<String> householdIds,
        Set<String> hiddenInHouseholdIds) {

    static RecipeCollectionResponse of(ReadableCollection readable, CookpalUser reader) {
        var collection = readable.collection();
        var mine = collection.isOwnedBy(reader);
        return new RecipeCollectionResponse(collection.getId(), collection.getTitle(), collection.isOnStartPage(),
                collection.getRule(), readable.recipeIds(), mine,
                mine ? null : DisplayNames.of(collection.getOwner()), readable.householdIds(),
                mine ? collection.getHiddenInHouseholdIds() : null);
    }
}
