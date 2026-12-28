package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.services.diary.DishService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** @param servedOn the day they are eaten, which for leftovers is later than the day it was cooked */
public record PlatesRequest(@NotNull LocalDate servedOn, @NotEmpty @Size(max = 50) List<@Valid Plate> plates) {

    /** @param grams for each pot, in their order; all zero takes the plate back */
    public record Plate(@NotNull Long memberId, @NotEmpty List<@NotNull @PositiveOrZero @Max(100_000) Float> grams) {
    }

    public List<DishService.Plate> servedPlates() {
        return plates.stream().map(plate -> new DishService.Plate(plate.memberId(), plate.grams())).toList();
    }
}
