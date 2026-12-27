package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.recipe.CollectionFilter;
import com.sterul.opencookbookapiserver.services.collections.CollectionInsights.CollectionUse;

/**
 * @param recipes null for an automatic collection
 * @param filters what fills an automatic one, without the values
 */
public record AdminRecipeCollectionResponse(Long id, String title, String ownerEmailAddress, boolean automatic,
        Long recipes, List<CollectionFilter> filters, boolean onStartPage, boolean hiddenInAHousehold, Instant createdOn,
        Instant lastChange) {

    public static AdminRecipeCollectionResponse of(CollectionUse use) {
        var collection = use.collection();
        return new AdminRecipeCollectionResponse(collection.getId(), collection.getTitle(),
                collection.getOwner().getEmailAddress(), collection.isAutomatic(), use.recipes(), use.filters(),
                collection.isOnStartPage(), use.hiddenInAHousehold(), collection.getCreatedOn(),
                collection.getLastChange());
    }
}
