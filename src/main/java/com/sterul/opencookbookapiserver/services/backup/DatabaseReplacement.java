package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.FailureReason;

import lombok.extern.slf4j.Slf4j;

/** Puts the database of a backup in the place of the current one, and brings an older one up to date. */
@Component
@Slf4j
class DatabaseReplacement {

    private final PostgresTools postgres;
    private final BackupStore store;
    private final ObjectProvider<Flyway> flyway;

    DatabaseReplacement(PostgresTools postgres, BackupStore store, ObjectProvider<Flyway> flyway) {
        this.postgres = postgres;
        this.store = store;
        this.flyway = flyway;
    }

    /** The current database is gone, except for its copy in the backup folder. */
    static class NotPutBackException extends BackupException {

        NotPutBackException(Path copy, Throwable cause) {
            super("The backup could not be updated, and the previous database could not be put back. Its copy is "
                    + copy, cause);
        }
    }

    /** For a backup of this server's schema version. A failure leaves the current database as it was. */
    void replaceWith(BackupReader backup) throws IOException {
        try (var dump = backup.openDatabase()) {
            postgres.restore(dump);
        }
    }

    /**
     * For a backup of an older schema version: also runs the migrations it has missed. A failure leaves the current
     * database as it was.
     *
     * @throws NotPutBackException when even that failed
     */
    void replaceWithOlder(BackupReader backup) throws IOException {
        var copy = store.createDatabaseCopy();
        try {
            try (var target = Files.newOutputStream(copy)) {
                postgres.dumpWithSignIns(target);
            }
            log.info("Until the backup is updated, a copy of the current database is {}", copy);
            replaceWith(backup);
        } catch (Throwable e) {
            store.discard(copy);
            throw e;
        }
        migrateOrPutBack(copy);
        store.discard(copy);
    }

    private void migrateOrPutBack(Path copy) {
        try {
            flyway.getObject().migrate();
        } catch (Throwable e) {
            log.warn("The backup's database could not be updated; putting the previous one back", e);
            putBack(copy, e);
            store.discard(copy);
            throw new BackupException("The backup's data could not be updated to this version of CookPal: "
                    + FailureReason.of(e), e);
        }
    }

    private void putBack(Path copy, Throwable reason) {
        try (var previous = Files.newInputStream(copy)) {
            postgres.restore(previous);
        } catch (Throwable e) {
            e.addSuppressed(reason);
            throw new NotPutBackException(copy, e);
        }
    }
}
