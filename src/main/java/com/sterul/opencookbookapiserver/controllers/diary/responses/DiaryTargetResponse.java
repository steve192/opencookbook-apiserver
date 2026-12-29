package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.entities.diary.DiaryTarget;

/**
 * Without amounts for somebody who just keeps track.
 *
 * @param mealShares          null where the day isn't divided
 * @param weekendExtraPercent how much more Saturday and Sunday get than the other days
 */
public record DiaryTargetResponse(LocalDate validFrom, Integer energyKcal, Integer protein, Integer carbohydrates,
        Integer fat, SharesPerMeal mealShares, int weekendExtraPercent) {

    public static DiaryTargetResponse of(DiaryTarget target) {
        return new DiaryTargetResponse(target.getValidFrom(), target.getEnergyKcal(), target.getProtein(),
                target.getCarbohydrates(), target.getFat(), SharesPerMeal.of(target.getMealShares()),
                target.getWeekendExtraPercent());
    }
}
