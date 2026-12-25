package com.sterul.opencookbookapiserver.controllers.admin.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param password left out for an export without encryption */
public record AdminUserExportRequest(@NotNull Long userId, @Size(min = 8, max = 100) String password) {
}
