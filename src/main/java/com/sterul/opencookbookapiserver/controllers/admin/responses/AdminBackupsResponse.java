package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.services.backup.BackupJobs;
import com.sterul.opencookbookapiserver.services.backup.BackupOrigin;
import com.sterul.opencookbookapiserver.services.backup.StoredBackup;

/**
 * @param running null when no backup or restore runs
 * @param lastFailure null unless the last one failed
 * @param lostWithContainer whether the backups go when the container is recreated
 */
public record AdminBackupsResponse(List<Backup> backups, Running running, Failure lastFailure,
        boolean lostWithContainer) {

    /** @param userId whose data it holds; null for a backup of the instance */
    public record Backup(String id, BackupOrigin origin, BackupContent content, Instant createdAt, String appVersion,
            String schemaVersion, Long userId, boolean encrypted, long bytes) {

        static Backup of(StoredBackup backup) {
            var manifest = backup.manifest();
            return new Backup(backup.id(), backup.origin(), manifest.content(), manifest.createdAt(),
                    manifest.appVersion(), manifest.schemaVersion(), manifest.userId(), backup.encrypted(),
                    backup.bytes());
        }
    }

    public record Running(BackupJobs.Kind kind, Instant startedAt) {
    }

    public record Failure(BackupJobs.Kind kind, Instant startedAt, String reason) {
    }

    public static AdminBackupsResponse of(List<StoredBackup> backups, BackupJobs jobs, boolean lostWithContainer) {
        return new AdminBackupsResponse(backups.stream().map(Backup::of).toList(),
                jobs.running().map(job -> new Running(job.kind(), job.startedAt())).orElse(null),
                jobs.lastFailure().map(job -> new Failure(job.kind(), job.startedAt(), job.reason())).orElse(null),
                lostWithContainer);
    }
}
