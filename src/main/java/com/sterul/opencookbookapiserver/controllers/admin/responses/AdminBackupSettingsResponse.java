package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.DayOfWeek;
import java.time.LocalTime;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.entities.backup.BackupRhythm;
import com.sterul.opencookbookapiserver.entities.backup.BackupSettings;

/** Says that there is a password, never which. */
public record AdminBackupSettingsResponse(BackupRhythm rhythm, DayOfWeek dayOfWeek, LocalTime timeOfDay,
        String timeZone, BackupContent content, boolean encrypted, int keptBackups) {

    public static AdminBackupSettingsResponse of(BackupSettings settings) {
        return new AdminBackupSettingsResponse(settings.getRhythm(), settings.getDayOfWeek(), settings.getTimeOfDay(),
                settings.getTimeZone(), settings.getContent(), settings.getPassword() != null,
                settings.getKeptBackups());
    }
}
