package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.time.LocalDate;

import com.sterul.opencookbookapiserver.services.WeekplanInsights.PlanUse;

/** One plan over all its days; the drafts are those generated recently. */
public record AdminWeekplanResponse(AdminScopeResponse scope, long plannedDays, long recipeMeals, long quickMeals,
        long leftoverMeals, LocalDate firstDate, LocalDate lastDate, Instant lastChange, long draftsGenerated,
        long draftsAccepted) {

    public static AdminWeekplanResponse of(PlanUse plan) {
        var meals = plan.meals();
        return new AdminWeekplanResponse(AdminScopeResponse.of(plan.scope()), plan.plannedDays(), meals.recipe(),
                meals.quick(), meals.leftover(), plan.firstDate(), plan.lastDate(), plan.lastChange(),
                plan.draftsGenerated(), plan.draftsAccepted());
    }
}
