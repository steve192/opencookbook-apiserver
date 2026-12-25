package com.sterul.opencookbookapiserver.services.backup;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.entities.backup.BackupRhythm;
import com.sterul.opencookbookapiserver.entities.backup.BackupSettings;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.BackupSettingsRepository;

/** When and how the server takes backups by itself. */
@Service
@Transactional
public class BackupSettingsService {

    private final BackupSettingsRepository repository;
    private final Clock clock;

    public BackupSettingsService(BackupSettingsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** @param password null keeps the one already set */
    public record Change(BackupRhythm rhythm, DayOfWeek dayOfWeek, LocalTime timeOfDay, ZoneId timeZone,
            BackupContent content, boolean encrypted, @Nullable String password, int keptBackups) {
    }

    @Transactional(readOnly = true)
    public BackupSettings get() {
        return repository.findById(BackupSettings.ROW_ID).orElseThrow(
                () -> new IllegalStateException("The backup_settings row is missing; the migrations insert it"));
    }

    public BackupSettings update(Change change) {
        BackupService.requireWholeInstance(change.content());
        var settings = get();
        settings.setRhythm(change.rhythm());
        settings.setDayOfWeek(change.dayOfWeek());
        settings.setTimeOfDay(change.timeOfDay());
        settings.setTimeZone(change.timeZone().getId());
        settings.setContent(change.content());
        settings.setPassword(passwordAfter(change, settings.getPassword()));
        settings.setKeptBackups(change.keptBackups());
        settings.setChangedAt(clock.instant());
        return repository.save(settings);
    }

    private static @Nullable String passwordAfter(Change change, @Nullable String current) {
        if (!change.encrypted()) {
            return null;
        }
        var password = change.password() == null ? current : change.password();
        if (password == null) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED, "Encrypted backups need a password", null);
        }
        return password;
    }
}
