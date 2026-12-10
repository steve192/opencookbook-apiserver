package com.sterul.opencookbookapiserver.controllers.admin.responses;

import com.sterul.opencookbookapiserver.entities.PlanScope;

/** Whose a list or a plan is: one person's, or one household's. The other half is null. */
public record AdminScopeResponse(Long userId, String emailAddress, String householdId, String householdName) {

    public static AdminScopeResponse of(PlanScope scope) {
        return switch (scope) {
            case PlanScope.Personal(var owner) ->
                    new AdminScopeResponse(owner.getUserId(), owner.getEmailAddress(), null, null);
            case PlanScope.OfHousehold(var household) ->
                    new AdminScopeResponse(null, null, household.getId(), household.getName());
        };
    }
}
