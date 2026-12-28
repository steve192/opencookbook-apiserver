package com.sterul.opencookbookapiserver.controllers.diary.requests;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** @param grams empty */
public record KitchenPotRequest(@NotBlank @Size(max = 60) String name, @NotNull @Positive @Max(100_000) Float grams) {
}
