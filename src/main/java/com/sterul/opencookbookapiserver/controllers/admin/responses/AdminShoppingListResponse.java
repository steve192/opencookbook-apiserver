package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.services.shopping.ShoppingInsights.ListUse;

/** @param name null for a default list nobody renamed */
public record AdminShoppingListResponse(Long id, String name, AdminScopeResponse scope,
        long itemsOnList, long boughtRecently, long regularItems, long peopleChanging, Instant createdOn,
        Instant lastChange) {

    public static AdminShoppingListResponse of(ListUse use) {
        var list = use.list();
        return new AdminShoppingListResponse(list.getId(), list.getName(),
                AdminScopeResponse.of(PlanScope.of(list)), use.itemsOnList(), use.boughtRecently(),
                use.regularItems(), use.peopleChanging(), list.getCreatedOn(), list.getLastChange());
    }
}
