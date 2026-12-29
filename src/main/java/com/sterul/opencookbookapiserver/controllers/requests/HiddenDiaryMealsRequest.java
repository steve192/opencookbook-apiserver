package com.sterul.opencookbookapiserver.controllers.requests;

import java.util.Set;

import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param meals never all of them, as a diary needs one */
public record HiddenDiaryMealsRequest(@NotNull @Size(max = 3) Set<@NotNull DiaryMeal> meals) {
}
