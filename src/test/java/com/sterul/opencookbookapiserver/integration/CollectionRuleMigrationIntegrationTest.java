package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** V55 on a version 54 database with collections that fill themselves. */
class CollectionRuleMigrationIntegrationTest extends MigrationFromVersionTestBase {

    CollectionRuleMigrationIntegrationTest() {
        super("54");
    }

    @Test
    void aCarbohydrateLimitBecomesLowCarb() {
        jdbc.update("INSERT INTO recipe_collection (id, title, rule) VALUES "
                + "(1, 'Limited', '{\"maxMinutes\": 30, \"maxCarbohydrates\": 20}'), "
                + "(2, 'Quick', '{\"maxMinutes\": 30, \"maxCarbohydrates\": null}'), "
                + "(3, 'By hand', NULL)");

        migrate();

        assertEquals(List.of("{\"macroStyle\": \"LOW_CARB\", \"maxMinutes\": 30}", "{\"maxMinutes\": 30}"),
                jdbc.queryForList("SELECT rule::text FROM recipe_collection WHERE rule IS NOT NULL ORDER BY id",
                        String.class));
        assertEquals("By hand", jdbc.queryForObject("SELECT title FROM recipe_collection WHERE rule IS NULL",
                String.class));
    }
}
