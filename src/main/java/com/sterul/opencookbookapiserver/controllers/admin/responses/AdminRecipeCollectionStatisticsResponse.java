package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.services.collections.CollectionInsights;
import com.sterul.opencookbookapiserver.services.insights.Count;

public record AdminRecipeCollectionStatisticsResponse(long filledByHand, long automatic, long people,
        long recipesInCollections, long empty, long onStartPage, long hiddenInAHousehold, List<Count> filters,
        long peopleChanging, long created, long recipeChanges, long settingsChanges, long deleted) {

    public static AdminRecipeCollectionStatisticsResponse of(CollectionInsights.Overview overview) {
        return new AdminRecipeCollectionStatisticsResponse(overview.filledByHand(), overview.automatic(),
                overview.people(), overview.recipesInCollections(), overview.empty(), overview.onStartPage(),
                overview.hiddenInAHousehold(), overview.filters(), overview.peopleChanging(), overview.created(),
                overview.recipeChanges(), overview.settingsChanges(), overview.deleted());
    }
}
