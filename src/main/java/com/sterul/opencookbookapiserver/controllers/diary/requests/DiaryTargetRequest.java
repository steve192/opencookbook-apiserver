package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.controllers.diary.responses.SharesPerMeal;
import com.sterul.opencookbookapiserver.services.diary.DiaryTargetService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * @param validFrom           the day it starts on, in the person's own calendar
 * @param energyKcal          of an average day of the week, like the grams
 * @param mealShares          left out, the day isn't divided
 * @param weekendExtraPercent how much more Saturday and Sunday get than the other days; left out, every day is alike
 */
public record DiaryTargetRequest(
        @NotNull LocalDate validFrom,
        @Min(DiaryTargetService.LOWEST_ENERGY_KCAL) @Max(20_000) Integer energyKcal,
        @Min(0) @Max(2_000) Integer protein,
        @Min(0) @Max(5_000) Integer carbohydrates,
        @Min(0) @Max(2_000) Integer fat,
        @Valid SharesPerMeal mealShares,
        @Min(0) @Max(100) Integer weekendExtraPercent) {

    @AssertTrue
    @JsonIgnore
    public boolean isEnoughOnEveryDay() {
        return energyKcal == null || DiaryTargetService.weekdayEnergyKcal(energyKcal, weekendExtra()) >= DiaryTargetService.LOWEST_ENERGY_KCAL;
    }

    public DiaryTargetService.Goal toGoal() {
        return new DiaryTargetService.Goal(energyKcal, protein, carbohydrates, fat,
                mealShares == null ? null : mealShares.toShares(), weekendExtra());
    }

    private int weekendExtra() {
        return weekendExtraPercent == null ? 0 : weekendExtraPercent;
    }
}
