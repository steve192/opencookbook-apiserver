package com.sterul.opencookbookapiserver.entities.backup;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;

import org.jspecify.annotations.Nullable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import lombok.Data;
import lombok.ToString;

/** When and how the server takes backups by itself. A single row, inserted by the migration. */
@Entity
@Data
public class BackupSettings {

    public static final long ROW_ID = 1;

    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BackupRhythm rhythm;

    /** Used by the weekly rhythm only. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DayOfWeek dayOfWeek;

    @Column(nullable = false)
    private LocalTime timeOfDay;

    /** The zone the time is meant in. */
    @Column(nullable = false, length = 64)
    private String timeZone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private BackupContent content;

    /** Null leaves automatic backups unencrypted. */
    @Nullable
    @ToString.Exclude
    @Column(length = 100)
    private String password;

    /** How many automatic backups stay. */
    @Column(nullable = false)
    private int keptBackups;

    @Column(nullable = false)
    private Instant changedAt;
}
