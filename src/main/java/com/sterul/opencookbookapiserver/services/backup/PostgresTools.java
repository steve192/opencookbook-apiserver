package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.postgresql.Driver;
import org.postgresql.PGProperty;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.FailureReason;

/** Postgres' own programs for dumping and restoring this instance's database. */
@Component
class PostgresTools {

    private static final int REPORTED_OUTPUT = 500;
    private static final FileAttribute<?> OWNER_ONLY =
            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));

    private final String directory;
    private final JdbcConnectionDetails connection;
    private final JdbcClient jdbc;

    PostgresTools(OpencookbookConfiguration configuration, JdbcConnectionDetails connection, JdbcClient jdbc) {
        this.directory = configuration.getBackup().getPostgresToolsDirectory();
        this.connection = connection;
        this.jdbc = jdbc;
    }

    /** Talks to a running program over its input and output. */
    private interface Exchange {
        void with(Process process) throws IOException;
    }

    /** Leaves the stream open. */
    void dump(OutputStream target) throws IOException {
        run(List.of("pg_dump", "--format=custom", "--no-owner", "--no-privileges",
                // A restore signs everybody out.
                "--exclude-table-data=refresh_token"), process -> {
            process.getOutputStream().close();
            process.getInputStream().transferTo(target);
        });
    }

    /** Replaces the database in one transaction: it ends up restored completely or not touched at all. */
    void restore(InputStream dump) throws IOException {
        endOpenTransactions();
        run(List.of("pg_restore", "--clean", "--if-exists", "--no-owner", "--no-privileges", "--single-transaction",
                "--exit-on-error", "--dbname=" + PGProperty.PG_DBNAME.getOrDefault(database())), process -> {
                    try (var input = process.getOutputStream()) {
                        dump.transferTo(input);
                    }
                });
    }

    /** One left open in a transaction, as a database tool may do, holds locks the restore would wait for for ever. */
    private void endOpenTransactions() {
        jdbc.sql("""
                SELECT pg_terminate_backend(pid) FROM pg_stat_activity
                WHERE datname = current_database() AND pid <> pg_backend_pid() AND state <> 'idle'""").query().listOfRows();
    }

    private void run(List<String> command, Exchange exchange) throws IOException {
        var output = Files.createTempFile("postgres-tool", ".log", OWNER_ONLY);
        try {
            var process = start(command, output);
            try {
                exchange.with(process);
                if (process.waitFor() != 0) {
                    throw new BackupException(command.getFirst() + " failed: " + lastOf(output));
                }
            } catch (IOException e) {
                // Usually the program giving up, whose output says why; otherwise our own side, such as a full disk.
                var said = lastOf(output);
                throw new BackupException(command.getFirst() + " failed: "
                        + (said.isEmpty() ? FailureReason.of(e) : said), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BackupException(command.getFirst() + " was interrupted", e);
            } finally {
                // It must not go on with half a dump, nor after its failure was reported.
                process.destroyForcibly().onExit().join();
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    private Process start(List<String> command, Path output) {
        var program = directory.isBlank() ? command.getFirst() : Path.of(directory, command.getFirst()).toString();
        var call = new ArrayList<>(command);
        call.set(0, program);
        var builder = new ProcessBuilder(call);
        builder.redirectError(output.toFile());
        var database = database();
        var environment = builder.environment();
        environment.put("PGHOST", PGProperty.PG_HOST.getOrDefault(database));
        environment.put("PGPORT", PGProperty.PG_PORT.getOrDefault(database));
        environment.put("PGDATABASE", PGProperty.PG_DBNAME.getOrDefault(database));
        environment.put("PGUSER", connection.getUsername());
        if (connection.getPassword() != null) {
            environment.put("PGPASSWORD", connection.getPassword());
        }
        var sslMode = PGProperty.SSL_MODE.getOrDefault(database);
        if (sslMode != null) {
            environment.put("PGSSLMODE", sslMode);
        }
        var sslRootCertificate = PGProperty.SSL_ROOT_CERT.getOrDefault(database);
        if (sslRootCertificate != null) {
            environment.put("PGSSLROOTCERT", sslRootCertificate);
        }
        try {
            return builder.start();
        } catch (IOException e) {
            throw new BackupException(program + " is not installed on the server", e);
        }
    }

    private Properties database() {
        var database = Driver.parseURL(connection.getJdbcUrl(), null);
        if (database == null) {
            throw new BackupException("The address of the database cannot be read");
        }
        return database;
    }

    private static String lastOf(Path output) throws IOException {
        var text = Files.readString(output).strip();
        return text.substring(Math.max(0, text.length() - REPORTED_OUTPUT));
    }
}
