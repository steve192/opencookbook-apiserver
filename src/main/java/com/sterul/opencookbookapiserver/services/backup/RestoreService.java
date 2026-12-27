package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;
import com.sterul.opencookbookapiserver.services.instance.Maintenance;
import com.sterul.opencookbookapiserver.services.instance.ServerRestart;
import com.sterul.opencookbookapiserver.services.instance.SetupService;

import lombok.extern.slf4j.Slf4j;

/**
 * Replaces the instance's data with a backup, then restarts the server so that nothing remembers the old data. A
 * backup of an older schema version is migrated on the way.
 */
@Service
@Slf4j
public class RestoreService {

    private static final Duration PATIENCE_WITH_REQUESTS = Duration.ofSeconds(30);

    private final BackupStore store;
    private final BackupService backups;
    private final BackupJobs jobs;
    private final DatabaseReplacement database;
    private final ImageFolder images;
    private final Maintenance maintenance;
    private final ServerRestart server;
    private final SetupService setup;
    private final UserRepository users;
    private final AuditLogService auditLog;
    private final Clock clock;

    public RestoreService(BackupStore store, BackupService backups, BackupJobs jobs,
            DatabaseReplacement database, ImageFolder images, Maintenance maintenance, ServerRestart server,
            SetupService setup, UserRepository users, AuditLogService auditLog, Clock clock) {
        this.store = store;
        this.backups = backups;
        this.jobs = jobs;
        this.database = database;
        this.images = images;
        this.maintenance = maintenance;
        this.server = server;
        this.setup = setup;
        this.users = users;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * Refuses at once what cannot be restored; the restoring itself goes on in the background.
     *
     * @param password null for a backup that is not encrypted
     * @param administrator the address of who asked for it; null during the setup of a new instance
     */
    public void restore(String id, @Nullable String password, @Nullable String administrator) {
        var backup = store.get(id);
        requireWholeInstance(backup.manifest());
        var schemaVersion = backups.schemaVersion();
        requireNotNewer(backup.manifest(), schemaVersion);
        var older = backup.manifest().isOlderThan(schemaVersion);
        try (var reader = new BackupReader(backup.file())) {
            reader.unlock(password);
        } catch (IOException | BackupException e) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED, e.getMessage(), e);
        }
        jobs.start(BackupJobs.Kind.RESTORE, () -> replaceData(backup, older, password, administrator));
    }

    static void requireWholeInstance(BackupManifest manifest) {
        if (!manifest.content().isRestorable()) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED,
                    "An export of one person's data cannot be restored", null);
        }
    }

    /** Migrations only lead forward. */
    private static void requireNotNewer(BackupManifest manifest, String schemaVersion) {
        if (manifest.isNewerThan(schemaVersion)) {
            var maker = manifest.appVersion() == null ? "" : " (" + manifest.appVersion() + ")";
            throw ApiException.withReason(ApiErrorCode.CONFLICT, "The backup is from a newer version of CookPal"
                    + maker + ". Update this server first, then restore it.", null);
        }
    }

    private void replaceData(StoredBackup backup, boolean older, @Nullable String password,
            @Nullable String administrator) throws IOException {
        log.info("Restoring backup {}", backup.id());
        var withImages = backup.manifest().content() == BackupContent.DATABASE_AND_IMAGES;
        try (var reader = new BackupReader(backup.file())) {
            reader.unlock(password);
            reader.verifyDatabase();
            var restoredImages = withImages ? reader.extractImages(images.createStaging()) : Set.<String>of();
            closeInstance();
            var replaced = false;
            try {
                if (administrator == null) {
                    // Somebody may have finished the setup while the backup was read.
                    setup.requireNotSetUp();
                }
                // The images first: the restored recipes never point to one that is missing.
                images.addStagedFor(() -> {
                    if (older) {
                        database.replaceWithOlder(reader);
                    } else {
                        database.replaceWith(reader);
                    }
                });
                replaced = true;
                log.info("Restored the database of backup {}", backup.id());
                auditLog.record(auditEntry(administrator, backup.manifest().content()));
                if (withImages) {
                    images.keepOnly(restoredImages);
                }
            } catch (DatabaseReplacement.NotPutBackException e) {
                replaced = true;
                throw e;
            } finally {
                // Once replaced, the instance stays closed: only the restarted server knows the restored data.
                if (replaced) {
                    server.restart();
                } else {
                    maintenance.open();
                }
            }
        } finally {
            images.discardStaging();
        }
    }

    private void closeInstance() {
        try {
            if (!maintenance.close(PATIENCE_WITH_REQUESTS)) {
                throw new BackupException("The server was too busy to stop for the restore; please try again");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BackupException("The server is shutting down", e);
        }
    }

    /** Written here, as the request's own entry went with the replaced log. */
    private AuditLogEntry auditEntry(@Nullable String administrator, BackupContent content) {
        return AuditLogEntry.builder()
                .at(clock.instant())
                .user(administrator == null ? null : users.findByEmailAddress(administrator))
                .action(AuditAction.ADMIN_BACKUP_RESTORED)
                .details(Map.of(AuditDetail.BACKUP_CONTENT.name(), content))
                .outcome(AuditOutcome.SUCCEEDED)
                .status(HttpStatus.ACCEPTED.value())
                .credential(administrator == null ? AuditCredential.NONE : AuditCredential.SESSION)
                .build();
    }
}
