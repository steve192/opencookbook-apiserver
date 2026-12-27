package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** V53 on a version 52 database with groups in use. */
class RecipeCollectionMigrationIntegrationTest extends MigrationFromVersionTestBase {

    RecipeCollectionMigrationIntegrationTest() {
        super("52");
    }

    @Test
    void groupsBecomeCollectionsHoldingTheSameRecipes() {
        jdbc.update("INSERT INTO recipe_group (id, title) VALUES (nextval('recipe_group_seq'), 'Dinner'), "
                + "(nextval('recipe_group_seq'), 'Empty')");
        jdbc.update("INSERT INTO recipe (id, title, servings) VALUES (1, 'Soup', 2), (2, 'Bread', 2)");
        // Nothing kept a recipe from being in a group twice.
        jdbc.update("INSERT INTO recipe_recipe_groups (recipe_id, recipe_groups_id) VALUES (1, 1), (1, 1), (2, 1)");
        jdbc.update("INSERT INTO audit_log (id, at, action, outcome, status, credential, target_type, target_id) "
                + "VALUES (1, now(), 'RECIPE_GROUP_CREATED', 'SUCCEEDED', 200, 'SESSION', 'RECIPE_GROUP', '1')");

        migrate();

        assertEquals(List.of("Dinner", "Empty"), jdbc.queryForList(
                "SELECT title FROM recipe_collection WHERE on_start_page AND rule IS NULL ORDER BY id", String.class));
        assertEquals(List.of(1L, 2L), jdbc.queryForList(
                "SELECT recipe_id FROM recipe_collection_recipe WHERE collection_id = 1 ORDER BY recipe_id", Long.class));
        assertEquals(3, nextval("recipe_collection_seq"));
        assertEquals("RECIPE_COLLECTION_CREATED RECIPE_COLLECTION", jdbc.queryForObject(
                "SELECT action || ' ' || target_type FROM audit_log", String.class));
    }
}
