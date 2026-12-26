package com.sterul.opencookbookapiserver.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.core.JdbcTemplate;

/** Migrations tested on a database at the version before them, filled by the test. */
abstract class MigrationFromVersionTestBase {

    protected JdbcTemplate jdbc;

    private final String versionBefore;

    protected MigrationFromVersionTestBase(String versionBefore) {
        this.versionBefore = versionBefore;
    }

    @BeforeEach
    void migrateToTheVersionBefore() {
        jdbc = new JdbcTemplate(TestDatabase.create());
        migrateTo(versionBefore);
    }

    protected void migrate() {
        flyway(MigrationVersion.LATEST).migrate();
    }

    protected void migrateTo(String version) {
        flyway(MigrationVersion.fromVersion(version)).migrate();
    }

    protected Flyway flyway(MigrationVersion target) {
        return Flyway.configure().dataSource(jdbc.getDataSource()).target(target).load();
    }

    protected long nextval(String sequence) {
        return jdbc.queryForObject("SELECT nextval('" + sequence + "')", Long.class);
    }
}
