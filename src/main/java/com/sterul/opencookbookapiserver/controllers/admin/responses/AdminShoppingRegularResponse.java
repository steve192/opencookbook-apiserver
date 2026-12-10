package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.shopping.Rhythm;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingRegular;

/** @param everyDays null until enough purchases show a rhythm */
public record AdminShoppingRegularResponse(Long id, String name, String listName, AdminScopeResponse scope,
        Integer everyDays, Instant lastBoughtAt, Instant suggestAt, State state) {

    public enum State {
        SUGGESTING, MUTED, NO_RHYTHM
    }

    public static AdminShoppingRegularResponse of(ShoppingRegular regular) {
        var list = regular.getList();
        var rhythm = regular.rhythm();
        return new AdminShoppingRegularResponse(regular.getId(), regular.getName(), list.getName(),
                AdminScopeResponse.of(PlanScope.of(list)),
                rhythm.map(Rhythm::everyDays).orElse(null), regular.getLastBoughtAt(), regular.getSuggestAt(),
                regular.isMuted() ? State.MUTED : rhythm.isPresent() ? State.SUGGESTING : State.NO_RHYTHM);
    }
}
