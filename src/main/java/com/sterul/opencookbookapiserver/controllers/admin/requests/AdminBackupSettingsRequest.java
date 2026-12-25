package com.sterul.opencookbookapiserver.controllers.admin.requests;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.entities.backup.BackupRhythm;
import com.sterul.opencookbookapiserver.services.backup.BackupSettingsService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param password left out to keep the one already set */
public record AdminBackupSettingsRequest(@NotNull BackupRhythm rhythm, @NotNull DayOfWeek dayOfWeek,
        @NotNull LocalTime timeOfDay, @NotNull ZoneId timeZone, @NotNull BackupContent content,
        @NotNull Boolean encrypted, @Size(min = 8, max = 100) String password,
        @NotNull @Min(1) @Max(1000) Integer keptBackups) {

    public BackupSettingsService.Change toChange() {
        return new BackupSettingsService.Change(rhythm, dayOfWeek, timeOfDay, timeZone, content, encrypted, password,
                keptBackups);
    }
}
