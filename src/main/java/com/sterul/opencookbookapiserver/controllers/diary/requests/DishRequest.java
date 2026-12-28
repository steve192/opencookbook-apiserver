package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.util.List;
import java.util.Set;

import com.sterul.opencookbookapiserver.services.diary.DishService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** @param pots the first holds whatever the others don't name */
public record DishRequest(
        @NotNull @Min(1) @Max(100) Integer servings,
        @NotEmpty @Size(max = DishService.MOST_POTS) List<@Valid Pot> pots) {

    /** @param grams of the finished food without the pot; null where nobody weighed it */
    public record Pot(@NotNull Set<@NotNull Long> ingredientIds, @Positive @Max(100_000) Float grams) {
    }

    public List<DishService.WeighedPot> weighedPots() {
        return pots.stream().map(pot -> new DishService.WeighedPot(pot.ingredientIds(), pot.grams())).toList();
    }
}
