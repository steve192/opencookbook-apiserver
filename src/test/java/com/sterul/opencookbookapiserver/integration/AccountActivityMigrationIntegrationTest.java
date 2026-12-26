package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** V40: existing accounts start their countdown at the migration, and Google-only ones count as linked. */
class AccountActivityMigrationIntegrationTest extends MigrationFromVersionTestBase {

    AccountActivityMigrationIntegrationTest() {
        super("39");
    }

    @Test
    void existingAccountsCountAsActiveNowAndPasswordlessOnesAsLinkedToGoogle() {
        jdbc.update("INSERT INTO cookpal_user (user_id, email_address, password_hash, activated)"
                + " VALUES (1, 'password@example.invalid', 'x', true)");
        jdbc.update("INSERT INTO cookpal_user (user_id, email_address, activated)"
                + " VALUES (2, 'google@example.invalid', true)");

        migrateTo("40");

        assertEquals(2, jdbc.queryForObject(
                "SELECT count(*) FROM cookpal_user WHERE last_active_at > now() - interval '1 minute'", Integer.class));
        assertNull(jdbc.queryForObject("SELECT last_sign_in_at FROM cookpal_user WHERE user_id = 1", Object.class));
        assertFalse(jdbc.queryForObject("SELECT google_linked FROM cookpal_user WHERE user_id = 1", Boolean.class));
        assertTrue(jdbc.queryForObject("SELECT google_linked FROM cookpal_user WHERE user_id = 2", Boolean.class));
        assertEquals(0, jdbc.queryForObject("SELECT inactivity_notices FROM cookpal_user WHERE user_id = 2", Integer.class));
    }
}
