package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.SecretTokens;

/**
 * V36 keeps refresh tokens as hashes. Apps signed in before it must stay signed in, so the tokens
 * they hold have to arrive as the hash they will be looked up by; expired ones may go.
 */
class RefreshTokenMigrationIntegrationTest extends MigrationFromVersionTestBase {

    RefreshTokenMigrationIntegrationTest() {
        super("35");
    }

    @Test
    void aTokenHandedOutBeforeIsFoundByItsHashAfterwards() {
        jdbc.update("INSERT INTO cookpal_user (user_id, email_address, password_hash, activated)"
                + " VALUES (1, 'migration@example.invalid', 'x', true)");
        jdbc.update("INSERT INTO refresh_token (token, owner_user_id, valid_until)"
                + " VALUES ('a-live-token', 1, now() + interval '30 days')");
        jdbc.update("INSERT INTO refresh_token (token, owner_user_id, valid_until)"
                + " VALUES ('an-expired-token', 1, now() - interval '1 day')");

        migrateTo("36");

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM refresh_token", Integer.class));
        assertEquals(SecretTokens.hash("a-live-token"),
                jdbc.queryForObject("SELECT token_hash FROM refresh_token", String.class));
        assertNotNull(jdbc.queryForObject("SELECT session_id FROM refresh_token", String.class));

        jdbc.update("DELETE FROM cookpal_user WHERE user_id = 1");
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM refresh_token", Integer.class),
                "an account takes its sign ins with it");
    }
}
