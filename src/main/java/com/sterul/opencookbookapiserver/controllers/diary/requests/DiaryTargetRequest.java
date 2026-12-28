package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.services.diary.DiaryTargetService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** @param validFrom the day it starts on, in the person's own calendar */
public record DiaryTargetRequest(
        @NotNull LocalDate validFrom,
        @Min(DiaryTargetService.LOWEST_ENERGY_KCAL) @Max(20_000) Integer energyKcal,
        @Min(0) @Max(2_000) Integer protein,
        @Min(0) @Max(5_000) Integer carbohydrates,
        @Min(0) @Max(2_000) Integer fat) {

    public DiaryTargetService.Goal toGoal() {
        return new DiaryTargetService.Goal(energyKcal, protein, carbohydrates, fat);
    }
}
