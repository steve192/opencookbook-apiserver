package com.sterul.opencookbookapiserver.integration;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Empty databases for tests, all on one Postgres that runs as long as the test process. */
final class TestDatabase {

    // V8__.sql carries an "OWNER to cookpal", so the migrations only apply as that role.
    private static final PostgreSQLContainer SERVER = new PostgreSQLContainer("postgres:16-alpine")
            .withUsername("cookpal");
    private static final AtomicInteger CREATED = new AtomicInteger();

    static {
        SERVER.start();
    }

    private TestDatabase() {
    }

    static DriverManagerDataSource create() {
        var name = "test_" + CREATED.incrementAndGet();
        new JdbcTemplate(database(SERVER.getDatabaseName())).execute("CREATE DATABASE " + name);
        return database(name);
    }

    static String containerId() {
        return SERVER.getContainerId();
    }

    private static DriverManagerDataSource database(String name) {
        var url = "jdbc:postgresql://" + SERVER.getHost() + ":" + SERVER.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT)
                + "/" + name;
        return new DriverManagerDataSource(url, SERVER.getUsername(), SERVER.getPassword());
    }
}
