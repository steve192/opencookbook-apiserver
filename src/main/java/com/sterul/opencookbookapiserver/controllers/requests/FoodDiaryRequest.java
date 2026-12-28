package com.sterul.opencookbookapiserver.controllers.requests;

import jakarta.validation.constraints.NotNull;

public record FoodDiaryRequest(@NotNull Boolean enabled) {
}
