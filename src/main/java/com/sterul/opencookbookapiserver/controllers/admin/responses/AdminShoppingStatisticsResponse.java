package com.sterul.opencookbookapiserver.controllers.admin.responses;

import com.sterul.opencookbookapiserver.services.shopping.ShoppingInsights;

public record AdminShoppingStatisticsResponse(long lists, long householdLists, long peopleWithAList,
        long itemsOnLists, long regularsWithARhythm, long listsWithARhythm, long mutedRegulars, long staples,
        Long medianSecondsListedToBought, long listsChanged, long peopleChangingLists, long addedTyped,
        long addedFromSuggestion, long addedForMeal, long addedForRecipe, long itemsBought, long itemsRemoved,
        long bringExports, long householdListsInJointUse, long suggestionsPostponed, long suggestionsMuted) {

    public static AdminShoppingStatisticsResponse of(ShoppingInsights.Overview overview) {
        var added = overview.additions();
        return new AdminShoppingStatisticsResponse(overview.lists(), overview.householdLists(),
                overview.peopleWithAList(), overview.itemsOnLists(), overview.regularsWithARhythm(),
                overview.listsWithARhythm(), overview.mutedRegulars(), overview.staples(),
                overview.medianSecondsListedToBought(), overview.listsChanged(), overview.peopleChangingLists(),
                added.typed(), added.fromSuggestion(), added.forMeal(), added.forRecipe(), overview.itemsBought(),
                overview.itemsRemoved(), overview.bringExports(), overview.householdListsInJointUse(),
                overview.suggestions().postponed(), overview.suggestions().muted());
    }
}
