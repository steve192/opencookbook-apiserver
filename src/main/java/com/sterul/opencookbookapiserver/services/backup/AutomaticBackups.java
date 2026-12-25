package com.sterul.opencookbookapiserver.services.backup;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;

/** Keeps the appointments of the backup settings, one missed while the server was down included. */
@Service
public class AutomaticBackups {

    private final BackupSettingsService settings;
    private final BackupService backups;
    private final BackupStore store;
    private final Clock clock;
    /** Of the last backup or of an attempt that failed, which waits for the next appointment. */
    private Instant lastAttempt = Instant.MIN;

    public AutomaticBackups(BackupSettingsService settings, BackupService backups, BackupStore store, Clock clock) {
        this.settings = settings;
        this.backups = backups;
        this.store = store;
        this.clock = clock;
    }

    public void takeIfDue() {
        var current = settings.get();
        var now = clock.instant();
        var due = BackupSchedule.latestAppointment(current, now)
                .filter(appointment -> appointment.isAfter(current.getChangedAt()))
                .filter(appointment -> appointment.isAfter(lastAttempt));
        if (due.isEmpty()) {
            return;
        }
        // The folder is asked only now, as reading it takes a while: after a start it knows more than this object.
        var keptByNewest = store.automatic().stream().findFirst()
                .map(newest -> newest.manifest().createdAt())
                .filter(createdAt -> !createdAt.isBefore(due.get()));
        if (keptByNewest.isPresent()) {
            lastAttempt = keptByNewest.get();
        } else if (backups.backUpAutomatically(current.getContent(), current.getPassword(),
                current.getKeptBackups())) {
            lastAttempt = now;
        }
    }
}
