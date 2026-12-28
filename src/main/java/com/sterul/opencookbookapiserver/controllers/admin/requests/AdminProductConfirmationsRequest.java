package com.sterul.opencookbookapiserver.controllers.admin.requests;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AdminProductConfirmationsRequest(@NotNull @Min(1) @Max(100) Integer households) {
}
