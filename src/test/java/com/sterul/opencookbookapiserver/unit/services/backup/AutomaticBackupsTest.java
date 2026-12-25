package com.sterul.opencookbookapiserver.unit.services.backup;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.entities.backup.BackupRhythm;
import com.sterul.opencookbookapiserver.entities.backup.BackupSettings;
import com.sterul.opencookbookapiserver.services.backup.AutomaticBackups;
import com.sterul.opencookbookapiserver.services.backup.BackupManifest;
import com.sterul.opencookbookapiserver.services.backup.BackupOrigin;
import com.sterul.opencookbookapiserver.services.backup.BackupService;
import com.sterul.opencookbookapiserver.services.backup.BackupSettingsService;
import com.sterul.opencookbookapiserver.services.backup.BackupStore;
import com.sterul.opencookbookapiserver.services.backup.StoredBackup;
import com.sterul.opencookbookapiserver.unit.MovableClock;

class AutomaticBackupsTest {

    /** A Monday; the clocks in Berlin are two hours ahead of UTC. */
    private static final Instant CONFIGURED = Instant.parse("2026-06-01T12:00:00Z");

    private final BackupSettingsService settingsService = mock();
    private final BackupService backups = mock();
    private final BackupStore store = mock();
    private final MovableClock clock = new MovableClock(CONFIGURED);
    private final AutomaticBackups automaticBackups =
            new AutomaticBackups(settingsService, backups, store, clock);
    private final BackupSettings settings = new BackupSettings();

    @BeforeEach
    void dailyAtThreeInBerlin() {
        settings.setRhythm(BackupRhythm.DAILY);
        settings.setDayOfWeek(DayOfWeek.WEDNESDAY);
        settings.setTimeOfDay(LocalTime.of(3, 0));
        settings.setTimeZone("Europe/Berlin");
        settings.setContent(BackupContent.DATABASE);
        settings.setPassword("secret-password");
        settings.setKeptBackups(5);
        settings.setChangedAt(CONFIGURED);
        when(settingsService.get()).thenReturn(settings);
        when(store.automatic()).thenReturn(List.of());
        when(backups.backUpAutomatically(any(), any(), anyInt())).thenReturn(true);
    }

    @Test
    void nothingIsTakenBeforeTheFirstAppointment() {
        automaticBackups.takeIfDue();
        clock.moveTo(Instant.parse("2026-06-02T00:59:59Z"));
        automaticBackups.takeIfDue();

        verifyTaken(0);
    }

    @Test
    void theAppointmentIsKeptOnceInItsOwnTimeZone() {
        clock.moveTo(Instant.parse("2026-06-02T01:00:00Z"));
        automaticBackups.takeIfDue();
        clock.advanceBy(Duration.ofMinutes(1));
        automaticBackups.takeIfDue();

        verify(backups, times(1)).backUpAutomatically(BackupContent.DATABASE, "secret-password", 5);
    }

    @Test
    void theTimeStaysTheSameWhenTheClocksChange() {
        clock.moveTo(Instant.parse("2026-12-02T01:30:00Z"));
        settings.setChangedAt(Instant.parse("2026-12-01T12:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(0);

        clock.moveTo(Instant.parse("2026-12-02T02:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(1);
    }

    @Test
    void aTimeTheClocksSkipIsKeptOnce() {
        settings.setTimeOfDay(LocalTime.of(2, 30));
        settings.setChangedAt(Instant.parse("2027-03-26T12:00:00Z"));
        when(store.automatic()).thenReturn(List.of(automaticBackupAt("2027-03-27T01:30:03Z")));
        clock.moveTo(Instant.parse("2027-03-27T23:30:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(0);

        // 02:30 does not exist on the 28th, so it is taken at 03:30.
        clock.moveTo(Instant.parse("2027-03-28T01:30:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(1);

        clock.moveTo(Instant.parse("2027-03-28T22:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(1);
    }

    @Test
    void aWeeklyBackupWaitsForItsDay() {
        settings.setRhythm(BackupRhythm.WEEKLY);
        clock.moveTo(Instant.parse("2026-06-02T12:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(0);

        clock.moveTo(Instant.parse("2026-06-03T01:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(1);

        clock.moveTo(Instant.parse("2026-06-10T00:59:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(1);

        clock.moveTo(Instant.parse("2026-06-10T01:00:00Z"));
        automaticBackups.takeIfDue();
        verifyTaken(2);
    }

    @Test
    void anAppointmentMissedWhileTheServerWasDownIsMadeUpFor() {
        when(store.automatic()).thenReturn(List.of(automaticBackupAt("2026-06-02T01:00:03Z")));
        clock.moveTo(Instant.parse("2026-06-03T09:00:00Z"));
        automaticBackups.takeIfDue();

        verifyTaken(1);
    }

    @Test
    void aRestartDoesNotRepeatTodaysBackup() {
        when(store.automatic()).thenReturn(List.of(automaticBackupAt("2026-06-03T01:00:03Z")));
        clock.moveTo(Instant.parse("2026-06-03T09:00:00Z"));
        automaticBackups.takeIfDue();

        verifyTaken(0);
    }

    @Test
    void aBackupThatHadToWaitForAnotherJobIsTriedAgain() {
        when(backups.backUpAutomatically(any(), any(), anyInt())).thenReturn(false);
        clock.moveTo(Instant.parse("2026-06-02T01:00:00Z"));
        automaticBackups.takeIfDue();
        clock.advanceBy(Duration.ofMinutes(1));
        automaticBackups.takeIfDue();

        verifyTaken(2);
    }

    @Test
    void nothingIsTakenWhenSwitchedOff() {
        settings.setRhythm(BackupRhythm.OFF);
        clock.advanceBy(Duration.ofDays(30));
        automaticBackups.takeIfDue();

        verify(backups, never()).backUpAutomatically(any(), any(), anyInt());
    }

    private void verifyTaken(int times) {
        verify(backups, times(times)).backUpAutomatically(any(), any(), anyInt());
    }

    private static StoredBackup automaticBackupAt(String createdAt) {
        return new StoredBackup("id", BackupOrigin.AUTOMATIC,
                new BackupManifest(1, BackupContent.DATABASE, Instant.parse(createdAt), null, "49", null), false, 1,
                Path.of("id.zip"));
    }
}
