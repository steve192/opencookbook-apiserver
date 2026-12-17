package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** V48 on a version 47 database whose log already holds cancelled recipe scans. */
class ScanAuditMigrationIntegrationTest extends MigrationFromVersionTestBase {

    ScanAuditMigrationIntegrationTest() {
        super("47");
    }

    @Test
    void cancelledRecipeScansBecomeCancelledScansAndNothingElseChanges() {
        logged(1, "RECIPE_SCAN_CANCELLED");
        logged(2, "RECIPE_SCAN_STARTED");

        migrate();

        assertEquals(List.of("SCAN_CANCELLED", "RECIPE_SCAN_STARTED"),
                jdbc.queryForList("SELECT action FROM audit_log ORDER BY id", String.class));
    }

    private void logged(long id, String action) {
        jdbc.update("INSERT INTO audit_log (id, at, action, outcome, status, credential) "
                + "VALUES (?, now(), ?, 'SUCCEEDED', 200, 'SESSION')", id, action);
    }
}
