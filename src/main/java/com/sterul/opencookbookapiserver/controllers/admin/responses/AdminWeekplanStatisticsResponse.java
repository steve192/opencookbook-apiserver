package com.sterul.opencookbookapiserver.controllers.admin.responses;

import com.sterul.opencookbookapiserver.services.WeekplanInsights;

public record AdminWeekplanStatisticsResponse(long personalPlans, long householdPlans, long plannedDays,
        long recipeMeals, long quickMeals, long leftoverMeals, Long medianDaysPlannedAhead, long peoplePlanning,
        long daySaves, long draftsGenerated, long draftsRerolled, long slotsRerolled, long draftsAccepted,
        long draftsDiscarded, long itemsListedForMeals) {

    public static AdminWeekplanStatisticsResponse of(WeekplanInsights.Overview overview) {
        var meals = overview.meals();
        return new AdminWeekplanStatisticsResponse(overview.personalPlans(), overview.householdPlans(),
                overview.plannedDays(), meals.recipe(), meals.quick(), meals.leftover(),
                overview.medianDaysPlannedAhead(), overview.peoplePlanning(), overview.daySaves(),
                overview.draftsGenerated(), overview.draftsRerolled(), overview.slotsRerolled(),
                overview.draftsAccepted(), overview.draftsDiscarded(), overview.itemsListedForMeals());
    }
}
