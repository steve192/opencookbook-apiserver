package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Pots stored before they had a position keep their order. */
class FoodDiaryConstraintsMigrationIntegrationTest extends MigrationFromVersionTestBase {

    FoodDiaryConstraintsMigrationIntegrationTest() {
        super("58");
    }

    @Test
    void potsKeepTheirOrder() {
        // Only the pots matter here, so what they belong to is left out.
        jdbc.execute("""
                BEGIN;
                SET LOCAL session_replication_role = replica;
                INSERT INTO cooked_dish_part (id, cooked_dish_id) VALUES (9, 1), (5, 1), (7, 2);
                COMMIT;""");

        migrate();

        assertEquals(List.of("5:0", "9:1", "7:0"), jdbc.queryForList(
                "SELECT id || ':' || position FROM cooked_dish_part ORDER BY cooked_dish_id, position", String.class));
    }
}
