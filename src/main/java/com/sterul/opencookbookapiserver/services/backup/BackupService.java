package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.RecipeImageRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

import lombok.extern.slf4j.Slf4j;

/** Takes backups. All of them the same way; an automatic one only starts by itself and makes room for the next. */
@Service
@Slf4j
public class BackupService {

    /** How long a person's exported data stays on the server. */
    private static final Duration USER_DATA_KEPT = Duration.ofDays(1);
    private static final Duration UNFINISHED_KEPT = Duration.ofDays(1);

    private final BackupStore store;
    private final BackupJobs jobs;
    private final PostgresTools postgres;
    private final UserDataExport userData;
    private final ImageFolder images;
    private final RecipeImageRepository imageRepository;
    private final UserRepository users;
    private final ObjectProvider<Flyway> flyway;
    /** Absent when the jar was not built by Maven, as when running from an IDE. */
    private final Optional<BuildProperties> buildProperties;
    private final Clock clock;

    public BackupService(BackupStore store, BackupJobs jobs, PostgresTools postgres, UserDataExport userData,
            ImageFolder images, RecipeImageRepository imageRepository, UserRepository users,
            ObjectProvider<Flyway> flyway, Optional<BuildProperties> buildProperties, Clock clock) {
        this.store = store;
        this.jobs = jobs;
        this.postgres = postgres;
        this.userData = userData;
        this.images = images;
        this.imageRepository = imageRepository;
        this.users = users;
        this.flyway = flyway;
        this.buildProperties = buildProperties;
        this.clock = clock;
    }

    private interface Contents {
        void writeTo(BackupWriter backup) throws IOException;
    }

    static void requireWholeInstance(BackupContent content) {
        if (!content.isRestorable()) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED, "One person's data is exported separately",
                    null);
        }
    }

    /** @param password null leaves the backup unencrypted */
    public void backUpNow(BackupContent content, @Nullable String password) {
        requireWholeInstance(content);
        jobs.start(BackupJobs.Kind.BACKUP, () -> backUp(content, password, BackupOrigin.MANUAL));
    }

    /** @param password null leaves the export unencrypted */
    public void exportUserData(Long userId, @Nullable String password) {
        if (!users.existsById(userId)) {
            throw new ElementNotFound();
        }
        jobs.start(BackupJobs.Kind.BACKUP, () -> take(BackupContent.USER_DATA, userId, password, BackupOrigin.MANUAL,
                backup -> userData.write(userId, backup)));
    }

    /**
     * Takes an automatic backup, then deletes the oldest ones beyond the number kept.
     *
     * @return false when another job is running
     */
    public boolean backUpAutomatically(BackupContent content, @Nullable String password, int kept) {
        return jobs.startIfFree(BackupJobs.Kind.BACKUP, () -> {
            backUp(content, password, BackupOrigin.AUTOMATIC);
            store.automatic().stream().skip(kept).forEach(store::delete);
        });
    }

    public void deleteExpired() {
        store.deleteUnfinishedBefore(clock.instant().minus(UNFINISHED_KEPT));
        var expiredBefore = clock.instant().minus(USER_DATA_KEPT);
        store.list().stream()
                .filter(backup -> backup.manifest().content() == BackupContent.USER_DATA)
                .filter(backup -> backup.manifest().createdAt().isBefore(expiredBefore))
                .forEach(store::delete);
    }

    /** The last migration of the running database. */
    public String schemaVersion() {
        return flyway.getObject().info().current().getVersion().getVersion();
    }

    private void backUp(BackupContent content, @Nullable String password, BackupOrigin origin) throws IOException {
        take(content, null, password, origin, backup -> {
            backup.add(BackupWriter.DATABASE, postgres::dump);
            if (content == BackupContent.DATABASE_AND_IMAGES) {
                // Read after the dump: an image added in between is one too many rather than one missing.
                for (var image : imageRepository.findAllUuids()) {
                    backup.addImage(images.fileOf(image));
                }
            }
        });
    }

    private void take(BackupContent content, @Nullable Long userId, @Nullable String password, BackupOrigin origin,
            Contents contents) throws IOException {
        log.info("Taking a backup of {}", content);
        var manifest = new BackupManifest(content, clock.instant(),
                buildProperties.map(BuildProperties::getVersion).orElse(null), schemaVersion(), userId);
        var unfinished = store.unfinished(UUID.randomUUID());
        try {
            try (var backup = new BackupWriter(unfinished, password)) {
                backup.addManifest(manifest);
                contents.writeTo(backup);
            }
            store.publish(unfinished, origin);
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }
}
