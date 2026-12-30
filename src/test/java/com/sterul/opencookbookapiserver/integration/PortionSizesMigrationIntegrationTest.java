package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Somebody could say they have the whole package of a product whose package nobody knows. */
class PortionSizesMigrationIntegrationTest extends MigrationFromVersionTestBase {

    PortionSizesMigrationIntegrationTest() {
        super("66");
    }

    @Test
    void onlyAPackageOfKnownSizeStaysAPortion() {
        jdbc.execute("""
                BEGIN;
                SET LOCAL session_replication_role = replica;
                INSERT INTO diary_food (id, gtin, name, unit, energy_kcal, package_size, portion_kind, portion_amount) VALUES
                    (1, '1', 'Muesli', 'GRAM', 1, NULL, 'PACKAGE', NULL), (2, '2', 'Muesli', 'GRAM', 1, 500, 'PACKAGE', NULL),
                    (3, '3', 'Muesli', 'GRAM', 1, NULL, 'PIECE', 12), (4, '4', 'Muesli', 'GRAM', 1, NULL, NULL, NULL);
                COMMIT;""");

        migrate();

        assertEquals(List.of("1:", "2:PACKAGE", "3:PIECE", "4:"), jdbc.queryForList(
                "SELECT id || ':' || coalesce(portion_kind, '') FROM diary_food ORDER BY id", String.class));
        for (var wrong : List.of("package_size = NULL WHERE id = 2", "portion_amount = 5 WHERE id = 2",
                "portion_amount = NULL WHERE id = 3", "portion_amount = 5 WHERE id = 4")) {
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.execute("UPDATE diary_food SET " + wrong));
        }
    }
}
