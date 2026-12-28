package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.entities.diary.DiaryTarget;

/** Without numbers for somebody who just keeps track. */
public record DiaryTargetResponse(LocalDate validFrom, Integer energyKcal, Integer protein, Integer carbohydrates,
        Integer fat) {

    public static DiaryTargetResponse of(DiaryTarget target) {
        return new DiaryTargetResponse(target.getValidFrom(), target.getEnergyKcal(), target.getProtein(),
                target.getCarbohydrates(), target.getFat());
    }
}
