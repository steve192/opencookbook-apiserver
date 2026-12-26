package com.sterul.opencookbookapiserver.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** V29 moves three collections out of their join tables onto the children themselves, keeping every row and its order. */
class CollectionForeignKeyMigrationTest extends MigrationFromVersionTestBase {

    CollectionForeignKeyMigrationTest() {
        super("28");
    }

    @Test
    void everyCollectionRowArrivesOnItsChildInTheOrderItHad() {
        seedJoinTables();

        migrateTo("29");

        assertEquals(7L, jdbc.queryForObject(
                "SELECT recipe_id FROM ingredient_need WHERE id = 100", Long.class),
                "the ingredient kept the recipe it belonged to");
        assertEquals(7L, jdbc.queryForObject(
                "SELECT recipe_id FROM recipe_image WHERE uuid = 'image-b'", Long.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT image_order FROM recipe_image WHERE uuid = 'image-b'", Integer.class),
                "which image is the title image is decided by this order");
        assertEquals(0, jdbc.queryForObject(
                "SELECT image_order FROM recipe_image WHERE uuid = 'image-a'", Integer.class));
        assertEquals(5L, jdbc.queryForObject(
                "SELECT weekplan_day_id FROM weekplan_day_recipe WHERE id = 'planned-a'", Long.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT recipe_order FROM weekplan_day_recipe WHERE id = 'planned-b'", Integer.class));

        // An image nobody attached keeps its null parent rather than being deleted.
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM recipe_image WHERE uuid = 'image-loose' AND recipe_id IS NULL",
                Integer.class));
    }

    private void seedJoinTables() {
        jdbc.update("INSERT INTO cookpal_user (user_id, email_address, password_hash, activated)"
                + " VALUES (1, 'migration@example.invalid', 'x', true)");
        jdbc.update("INSERT INTO recipe (id, title, servings, owner_user_id) VALUES (7, 'Soup', 2, 1)");
        // The ingredient itself is beside the point here, and its columns have moved twice.
        jdbc.update("INSERT INTO ingredient_need (id, amount, unit) VALUES (100, 1, 'g')");
        jdbc.update("INSERT INTO recipe_needed_ingredients (recipe_id, needed_ingredients_id) VALUES (7, 100)");

        jdbc.update("INSERT INTO recipe_image (uuid, owner_user_id) VALUES ('image-a', 1)");
        jdbc.update("INSERT INTO recipe_image (uuid, owner_user_id) VALUES ('image-b', 1)");
        jdbc.update("INSERT INTO recipe_image (uuid, owner_user_id) VALUES ('image-loose', 1)");
        jdbc.update("INSERT INTO recipe_images (recipe_id, images_uuid, image_order) VALUES (7, 'image-a', 0)");
        jdbc.update("INSERT INTO recipe_images (recipe_id, images_uuid, image_order) VALUES (7, 'image-b', 1)");

        jdbc.update("INSERT INTO weekplan_day (id, plan_date, owner_user_id) VALUES (5, '2026-01-01', 1)");
        jdbc.update("INSERT INTO weekplan_day_recipe (id, is_simple_recipe, recipe_id) VALUES ('planned-a', false, 7)");
        jdbc.update("INSERT INTO weekplan_day_recipe (id, is_simple_recipe, simple_recipe_text)"
                + " VALUES ('planned-b', true, 'Leftovers')");
        jdbc.update("INSERT INTO weekplan_day_recipes (weekplan_day_id, recipes_id, recipe_order)"
                + " VALUES (5, 'planned-a', 0)");
        jdbc.update("INSERT INTO weekplan_day_recipes (weekplan_day_id, recipes_id, recipe_order)"
                + " VALUES (5, 'planned-b', 1)");
    }
}
