package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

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
    /** Not pg_restore's own cleaning: it knows only what the dump holds, and fails on tables added since. */
    private static final String EMPTY_THE_DATABASE =
            "SET client_min_messages = warning; DROP SCHEMA public CASCADE; CREATE SCHEMA public";

    private final String directory;
    private final BackupStore store;
    private final JdbcConnectionDetails connection;
    private final JdbcClient jdbc;

    PostgresTools(OpencookbookConfiguration configuration, BackupStore store, JdbcConnectionDetails connection,
            JdbcClient jdbc) {
        this.directory = configuration.getBackup().getPostgresToolsDirectory();
        this.store = store;
        this.connection = connection;
        this.jdbc = jdbc;
    }

    /** Talks to a running program over its input and output. */
    private interface Exchange {
        void with(Process process) throws IOException;
    }

    /** For a backup, whose restore signs everybody out. Leaves the stream open. */
    void dump(OutputStream target) throws IOException {
        dump(target, List.of("--exclude-table-data=refresh_token"));
    }

    /** Leaves the stream open. */
    void dumpWithSignIns(OutputStream target) throws IOException {
        dump(target, List.of());
    }

    private void dump(OutputStream target, List<String> options) throws IOException {
        var command = new ArrayList<>(List.of("pg_dump", "--format=custom", "--no-owner", "--no-privileges",
                // Large, and downloaded again when it is missing
                "--exclude-table-data=open_food_facts_*"));
        command.addAll(options);
        run(command, Redirect.PIPE, Redirect.PIPE, process -> {
            process.getOutputStream().close();
            process.getInputStream().transferTo(target);
        });
    }

    /** Replaces the database in one transaction: it ends up restored completely or not touched at all. */
    void restore(InputStream dump) throws IOException {
        // A file in between, so that a dump that turns out to be damaged never reaches the database.
        var script = Files.createFile(store.unfinished(UUID.randomUUID()), BackupStore.OWNER_ONLY);
        try {
            run(List.of("pg_restore", "--no-owner", "--no-privileges", "--file=-"), Redirect.PIPE,
                    Redirect.to(script.toFile()), process -> {
                        try (var input = process.getOutputStream()) {
                            dump.transferTo(input);
                        }
                    });
            endOpenTransactions();
            // Read by psql itself: it would commit whatever arrived if this server stopped sending halfway.
            run(List.of("psql", "--no-psqlrc", "--quiet", "--single-transaction", "--set=ON_ERROR_STOP=1",
                    "--command=" + EMPTY_THE_DATABASE, "--file=-"), Redirect.from(script.toFile()), Redirect.DISCARD,
                    process -> { });
        } finally {
            store.discard(script);
        }
    }

    /** One left open in a transaction, as a database tool may do, holds locks the restore would wait for for ever. */
    private void endOpenTransactions() {
        jdbc.sql("""
                SELECT pg_terminate_backend(pid) FROM pg_stat_activity
                WHERE datname = current_database() AND pid <> pg_backend_pid() AND state <> 'idle'""").query().listOfRows();
    }

    private void run(List<String> command, Redirect input, Redirect output, Exchange exchange) throws IOException {
        var messages = Files.createTempFile("postgres-tool", ".log", BackupStore.OWNER_ONLY);
        try {
            var process = start(command, input, output, messages);
            try {
                exchange.with(process);
                if (process.waitFor() != 0) {
                    throw new BackupException(command.getFirst() + " failed: " + lastOf(messages));
                }
            } catch (IOException e) {
                // Usually the program giving up, whose output says why; otherwise our own side, such as a full disk.
                var said = lastOf(messages);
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
            store.discard(messages);
        }
    }

    private Process start(List<String> command, Redirect input, Redirect output, Path messages) {
        var program = directory.isBlank() ? command.getFirst() : Path.of(directory, command.getFirst()).toString();
        var call = new ArrayList<>(command);
        call.set(0, program);
        var builder = new ProcessBuilder(call);
        builder.redirectInput(input);
        builder.redirectOutput(output);
        builder.redirectError(messages.toFile());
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

    private static String lastOf(Path messages) throws IOException {
        var text = Files.readString(messages).strip();
        return text.substring(Math.max(0, text.length() - REPORTED_OUTPUT));
    }
}
