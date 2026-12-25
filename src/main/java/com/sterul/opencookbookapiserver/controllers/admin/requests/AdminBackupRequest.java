package com.sterul.opencookbookapiserver.controllers.admin.requests;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param password left out for a backup without encryption */
public record AdminBackupRequest(@NotNull BackupContent content, @Size(min = 8, max = 100) String password) {
}
