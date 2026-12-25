package com.sterul.opencookbookapiserver.services.backup;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;

import com.sterul.opencookbookapiserver.entities.backup.BackupRhythm;
import com.sterul.opencookbookapiserver.entities.backup.BackupSettings;

/** The appointments automatic backups are taken at. */
final class BackupSchedule {

    private BackupSchedule() {
    }

    /** The latest appointment up to now, whether or not it was kept; empty when automatic backups are off. */
    static Optional<Instant> latestAppointment(BackupSettings settings, Instant now) {
        if (settings.getRhythm() == BackupRhythm.OFF) {
            return Optional.empty();
        }
        var zone = ZoneId.of(settings.getTimeZone());
        var daily = settings.getRhythm() == BackupRhythm.DAILY;
        var today = LocalDate.ofInstant(now, zone);
        var day = daily ? today : today.with(TemporalAdjusters.previousOrSame(settings.getDayOfWeek()));
        var appointment = at(settings, day, zone);
        return Optional.of(appointment.isAfter(now) ? at(settings, day.minusDays(daily ? 1 : 7), zone) : appointment);
    }

    private static Instant at(BackupSettings settings, LocalDate day, ZoneId zone) {
        return day.atTime(settings.getTimeOfDay()).atZone(zone).toInstant();
    }
}
