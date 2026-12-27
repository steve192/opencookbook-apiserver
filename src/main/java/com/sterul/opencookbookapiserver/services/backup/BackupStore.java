package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

import lombok.extern.slf4j.Slf4j;

/** The backup folder. It alone says which backups exist, so restoring a database cannot lose any. */
@Component
@Slf4j
public class BackupStore {

    static final FileAttribute<?> OWNER_ONLY =
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));

    private static final String BACKUP_ENDING = ".zip";
    private static final String UNFINISHED_ENDING = ".part";
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    /** What a container writes to when nothing is mounted there. */
    private static final String CONTAINER_LAYER = "overlay";

    private final Path folder;
    private final Clock clock;

    public BackupStore(OpencookbookConfiguration configuration, Clock clock) {
        this.folder = Path.of(configuration.getBackup().getDirectory()).toAbsolutePath().normalize();
        this.clock = clock;
    }

    /** @return newest first; a file that is no backup is left out */
    public List<StoredBackup> list() {
        return files(BACKUP_ENDING).stream()
                .flatMap(file -> read(file).stream())
                .sorted(Comparator.comparing((StoredBackup backup) -> backup.manifest().createdAt()).reversed())
                .toList();
    }

    /** @return the ones the server took by itself, newest first */
    public List<StoredBackup> automatic() {
        return list().stream().filter(backup -> backup.origin() == BackupOrigin.AUTOMATIC).toList();
    }

    /** Looked up in the list, so an id can never name a file outside the folder. */
    public StoredBackup get(String id) {
        return list().stream().filter(backup -> backup.id().equals(id)).findFirst().orElseThrow(ElementNotFound::new);
    }

    public void delete(StoredBackup backup) {
        log.info("Deleting backup {}", backup.id());
        try {
            Files.deleteIfExists(backup.file());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Whether the folder goes when the container is recreated, as nothing is mounted there. */
    public boolean isLostWithContainer() {
        var existing = folder;
        while (!Files.exists(existing)) {
            existing = existing.getParent();
        }
        try {
            return Files.getFileStore(existing).type().equals(CONTAINER_LAYER);
        } catch (IOException e) {
            log.warn("Could not tell where the backup folder lies", e);
            return false;
        }
    }

    /** The file for a backup in the making; not listed until it is published. */
    Path unfinished(UUID id) throws IOException {
        Files.createDirectories(folder);
        return folder.resolve("." + id + UNFINISHED_ENDING);
    }

    /** An empty file for a dump of the current database; it stays until it is deleted, unlike an unfinished backup. */
    Path createDatabaseCopy() throws IOException {
        Files.createDirectories(folder);
        return Files.createFile(folder.resolve("database-before-restore-" + FILE_TIME.format(clock.instant())
                + ".dump"), OWNER_ONLY);
    }

    /** Never fails: a file left over must not turn a restore that is done into a failed one. */
    void discard(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete {}, which is no longer needed", file, e);
        }
    }

    StoredBackup publish(Path unfinished, BackupOrigin origin) throws IOException {
        var name = origin.filePrefix() + FILE_TIME.format(clock.instant()) + "-"
                + UUID.randomUUID().toString().substring(0, 8) + BACKUP_ENDING;
        var file = folder.resolve(name);
        Files.move(unfinished, file);
        log.info("Stored backup {}", name);
        return describe(file);
    }

    void deleteUnfinishedBefore(Instant time) {
        for (var file : files(UNFINISHED_ENDING)) {
            try {
                if (Files.getLastModifiedTime(file).toInstant().isBefore(time)) {
                    Files.delete(file);
                }
            } catch (IOException e) {
                log.warn("Could not delete the unfinished backup {}", file.getFileName(), e);
            }
        }
    }

    private List<Path> files(String ending) {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(ending))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Optional<StoredBackup> read(Path file) {
        try {
            return Optional.of(describe(file));
        } catch (IOException | BackupException e) {
            log.debug("Leaving {} out of the backups: {}", file.getFileName(), e.getMessage());
            return Optional.empty();
        }
    }

    private static StoredBackup describe(Path file) throws IOException {
        var name = file.getFileName().toString();
        try (var backup = new BackupReader(file)) {
            return new StoredBackup(name.substring(0, name.length() - BACKUP_ENDING.length()),
                    BackupOrigin.ofFile(name), backup.manifest(), backup.isEncrypted(), Files.size(file), file);
        }
    }
}
