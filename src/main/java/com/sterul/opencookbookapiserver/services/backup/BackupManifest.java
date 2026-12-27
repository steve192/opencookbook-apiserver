package com.sterul.opencookbookapiserver.services.backup;

import java.io.InputStream;
import java.time.Instant;
import java.util.Objects;

import org.flywaydb.core.api.MigrationVersion;
import org.jspecify.annotations.Nullable;

import com.sterul.opencookbookapiserver.entities.backup.BackupContent;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * What a backup says about itself. Readable without the password.
 *
 * @param schemaVersion the last migration of the database it was taken from
 * @param userId whose data an export holds; null for any other content
 */
public record BackupManifest(int formatVersion, BackupContent content, Instant createdAt, @Nullable String appVersion,
        String schemaVersion, @Nullable Long userId) {

    private static final int FORMAT_VERSION = 1;

    /** Its own, so that a change to how the API writes JSON cannot make stored backups unreadable. */
    private static final JsonMapper JSON = new JsonMapper();

    public BackupManifest {
        Objects.requireNonNull(content);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(schemaVersion);
        // Refuses what is no version.
        MigrationVersion.fromVersion(schemaVersion);
    }

    BackupManifest(BackupContent content, Instant createdAt, @Nullable String appVersion, String schemaVersion,
            @Nullable Long userId) {
        this(FORMAT_VERSION, content, createdAt, appVersion, schemaVersion, userId);
    }

    /** @throws BackupException when it is none of a format this server knows */
    static BackupManifest readFrom(InputStream entry) {
        try {
            var manifest = JSON.readValue(entry, BackupManifest.class);
            if (manifest.formatVersion() != FORMAT_VERSION) {
                throw new BackupException("The backup was written in a format this server does not know");
            }
            return manifest;
        } catch (JacksonException e) {
            throw new BackupException("The backup's description cannot be read", e);
        }
    }

    /** Whether its database misses migrations a server with the schema version has. */
    public boolean isOlderThan(String serversSchemaVersion) {
        return compareSchema(serversSchemaVersion) < 0;
    }

    /** Whether its database has migrations a server with the schema version does not know. */
    boolean isNewerThan(String serversSchemaVersion) {
        return compareSchema(serversSchemaVersion) > 0;
    }

    private int compareSchema(String serversSchemaVersion) {
        return MigrationVersion.fromVersion(schemaVersion)
                .compareTo(MigrationVersion.fromVersion(serversSchemaVersion));
    }

    byte[] toJson() {
        return JSON.writeValueAsBytes(this);
    }
}
