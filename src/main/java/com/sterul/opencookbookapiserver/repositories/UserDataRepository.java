package com.sterul.opencookbookapiserver.repositories;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import com.sterul.opencookbookapiserver.entities.recipe.Diet;

/**
 * Everything stored about one person, as JSON built by Postgres. A column added to one of these tables is included by
 * itself; one that holds a secret has to be taken out here.
 */
@Repository
public class UserDataRepository {

    private static final int FETCH_SIZE = 500;

    /** By the kind of data. Each query selects one JSON object per row for the account :user. */
    private static final Map<String, String> QUERIES = new TreeMap<>(Map.ofEntries(
            Map.entry("account", """
                    SELECT to_jsonb(u) - 'password_hash' FROM cookpal_user u WHERE u.user_id = :user"""),
            Map.entry("recipes", """
                    SELECT to_jsonb(r) || jsonb_build_object(
                        'recipe_type', (string_to_array('%s', ','))[r.recipe_type + 1],
                        'ingredients', (SELECT jsonb_agg(jsonb_build_object('name', i.name, 'amount', n.amount,
                                'unit', n.unit, 'note', n.note) ORDER BY n.id)
                            FROM ingredient_need n LEFT JOIN ingredient i ON i.id = n.ingredient_id
                            WHERE n.recipe_id = r.id),
                        'preparation_steps', (SELECT jsonb_agg(s.preparation_steps)
                            FROM recipe_preparation_steps s WHERE s.recipe_id = r.id),
                        'meal_types', (SELECT jsonb_agg(m.meal_type) FROM recipe_meal_type m WHERE m.recipe_id = r.id),
                        'images', (SELECT jsonb_agg(p.uuid ORDER BY p.image_order)
                            FROM recipe_image p WHERE p.recipe_id = r.id))
                    FROM recipe r WHERE r.owner_user_id = :user ORDER BY r.id"""
                    .formatted(StringUtils.arrayToCommaDelimitedString(Diet.values()))),
            Map.entry("recipe-collections", """
                    SELECT to_jsonb(c) || jsonb_build_object(
                        'recipes', (SELECT jsonb_agg(jsonb_build_object('id', r.id, 'title', r.title) ORDER BY r.id)
                            FROM recipe_collection_recipe l JOIN recipe r ON r.id = l.recipe_id
                            WHERE l.collection_id = c.id),
                        'hidden_in_households', (SELECT jsonb_agg(h.household_id)
                            FROM recipe_collection_hidden_in h WHERE h.collection_id = c.id))
                    FROM recipe_collection c WHERE c.owner_user_id = :user ORDER BY c.id"""),
            Map.entry("favourite-recipes", """
                    SELECT jsonb_build_object('recipe_id', r.id, 'title', r.title)
                    FROM favourite_recipe f JOIN recipe r ON r.id = f.recipe_id
                    WHERE f.user_id = :user ORDER BY r.id"""),
            Map.entry("cooked-recipes", """
                    SELECT jsonb_build_object('recipe_id', r.id, 'title', r.title, 'cooked_on', c.cooked_on)
                    FROM cooked_recipe c JOIN recipe r ON r.id = c.recipe_id
                    WHERE c.user_id = :user ORDER BY c.cooked_on, r.id"""),
            Map.entry("images", """
                    SELECT to_jsonb(p) FROM recipe_image p WHERE p.owner_user_id = :user ORDER BY p.created_on"""),
            Map.entry("ingredients", """
                    SELECT to_jsonb(i) || jsonb_build_object(
                        'portions', (SELECT jsonb_agg(to_jsonb(o) - 'ingredient_id')
                            FROM ingredient_portion_override o WHERE o.ingredient_id = i.id))
                    FROM ingredient i WHERE i.owner_user_id = :user ORDER BY i.id"""),
            Map.entry("weekplan", """
                    SELECT to_jsonb(d) || jsonb_build_object(
                        'meals', (SELECT jsonb_agg((to_jsonb(m) - 'weekplan_day_id')
                                || jsonb_build_object('recipe_title', r.title) ORDER BY m.recipe_order)
                            FROM weekplan_day_recipe m LEFT JOIN recipe r ON r.id = m.recipe_id
                            WHERE m.weekplan_day_id = d.id))
                    FROM weekplan_day d WHERE d.owner_user_id = :user ORDER BY d.plan_date"""),
            Map.entry("planning-profiles", """
                    SELECT to_jsonb(p) || jsonb_build_object(
                        'meals', (SELECT jsonb_agg(to_jsonb(m) - 'profile_id')
                            FROM planning_profile_meal m WHERE m.profile_id = p.id),
                        'pantry', (SELECT jsonb_agg(jsonb_build_object('name', i.name, 'amount', s.amount,
                                'unit', s.unit))
                            FROM planning_profile_pantry s JOIN ingredient i ON i.id = s.ingredient_id
                            WHERE s.profile_id = p.id),
                        'avoided', (SELECT jsonb_agg(i.name)
                            FROM planning_profile_avoided a JOIN ingredient i ON i.id = a.ingredient_id
                            WHERE a.profile_id = p.id))
                    FROM planning_profile p WHERE p.owner_user_id = :user ORDER BY p.id"""),
            Map.entry("plan-drafts", """
                    SELECT to_jsonb(d) || jsonb_build_object(
                        'slots', (SELECT jsonb_agg((to_jsonb(s) - 'draft_id') || jsonb_build_object(
                                'terms', (SELECT jsonb_object_agg(t.term, t.term_value)
                                    FROM plan_draft_slot_term t WHERE t.slot_id = s.id)) ORDER BY s.plan_date)
                            FROM plan_draft_slot s WHERE s.draft_id = d.id))
                    FROM plan_draft d WHERE d.owner_user_id = :user ORDER BY d.id"""),
            Map.entry("shopping-lists", """
                    SELECT to_jsonb(l) || jsonb_build_object(
                        'items', (SELECT jsonb_agg((to_jsonb(i) - 'list_id') || jsonb_build_object(
                                'meals', (SELECT jsonb_agg(to_jsonb(m) - 'shopping_item_id')
                                    FROM shopping_item_source m WHERE m.shopping_item_id = i.id)) ORDER BY i.created_on)
                            FROM shopping_item i WHERE i.list_id = l.id),
                        'regular_items', (SELECT jsonb_agg(to_jsonb(g) - 'list_id' ORDER BY g.name)
                            FROM shopping_regular g WHERE g.list_id = l.id))
                    FROM shopping_list l WHERE l.owner_user_id = :user ORDER BY l.created_on"""),
            Map.entry("shopping-items-on-household-lists", """
                    SELECT to_jsonb(i) || jsonb_build_object(
                        'meals', (SELECT jsonb_agg(to_jsonb(m) - 'shopping_item_id')
                            FROM shopping_item_source m WHERE m.shopping_item_id = i.id))
                    FROM shopping_item i JOIN shopping_list l ON l.id = i.list_id
                    WHERE i.added_by_user_id = :user AND l.household_id IS NOT NULL ORDER BY i.created_on"""),
            Map.entry("shopping-history", """
                    SELECT (to_jsonb(e) - 'actor_user_id') || jsonb_build_object(
                        'meals', (SELECT jsonb_agg(to_jsonb(m) - 'shopping_list_event_id')
                            FROM shopping_list_event_source m WHERE m.shopping_list_event_id = e.id))
                    FROM shopping_list_event e
                    WHERE e.actor_user_id = :user ORDER BY e.at"""),
            Map.entry("shopping-staples", """
                    SELECT to_jsonb(s) FROM shopping_staple s WHERE s.user_id = :user ORDER BY s.name"""),
            Map.entry("features-tried-out",
                    "SELECT to_jsonb(f) - 'user_id' FROM feature_tester f WHERE f.user_id = :user ORDER BY f.feature"),
            Map.entry("food-diary", """
                    SELECT to_jsonb(e) - 'user_id' FROM diary_entry e
                    WHERE e.user_id = :user ORDER BY e.eaten_on, e.created_on"""),
            Map.entry("food-diary-targets",
                    "SELECT to_jsonb(t) - 'user_id' FROM diary_target t WHERE t.user_id = :user ORDER BY t.valid_from"),
            Map.entry("food-diary-products",
                    "SELECT to_jsonb(f) FROM diary_food f WHERE f.owner_user_id = :user ORDER BY f.name"),
            Map.entry("kitchen-pots",
                    "SELECT to_jsonb(p) - 'owner_user_id' FROM kitchen_pot p WHERE p.owner_user_id = :user ORDER BY p.name"),
            Map.entry("cooked-dishes", """
                    SELECT to_jsonb(d) || jsonb_build_object(
                        'recipe_title', r.title,
                        'pots', (SELECT jsonb_agg(jsonb_build_object('grams', p.grams,
                                'ingredients', (SELECT jsonb_agg(i.name ORDER BY i.name)
                                    FROM cooked_dish_part_ingredient pi JOIN ingredient i ON i.id = pi.ingredient_id
                                    WHERE pi.part_id = p.id)) ORDER BY p.position)
                            FROM cooked_dish_part p WHERE p.cooked_dish_id = d.id),
                        'ingredients', (SELECT jsonb_agg(to_jsonb(l) - 'cooked_dish_id'
                                || jsonb_build_object('name', i.name, 'product', nullif(concat_ws(' ', f.brand, f.name), '')) ORDER BY l.position)
                            FROM cooked_dish_ingredient l JOIN ingredient i ON i.id = l.ingredient_id
                            LEFT JOIN diary_food f ON f.id = l.diary_food_id WHERE l.cooked_dish_id = d.id))
                    FROM cooked_dish d LEFT JOIN recipe r ON r.id = d.recipe_id
                    WHERE d.owner_user_id = :user ORDER BY d.cooked_on"""),
            Map.entry("plates-served-to-you", """
                    SELECT to_jsonb(p) - 'served_by_user_id' FROM served_plate p
                    WHERE p.member_user_id = :user ORDER BY p.served_on"""),
            Map.entry("shared-recipes", """
                    SELECT to_jsonb(s) - 'id' FROM share s WHERE s.owner_user_id = :user ORDER BY s.created_on"""),
            Map.entry("households", """
                    SELECT to_jsonb(m) || jsonb_build_object('household_name', h.name)
                    FROM household_membership m JOIN household h ON h.id = m.household_id
                    WHERE m.member_user_id = :user ORDER BY m.created_on"""),
            Map.entry("household-invites", """
                    SELECT to_jsonb(i) - 'id' FROM household_invite i
                    WHERE i.created_by_user_id = :user ORDER BY i.created_on"""),
            Map.entry("invitations", """
                    SELECT to_jsonb(i) - 'id' FROM invitation i
                    WHERE i.created_by_user_id = :user ORDER BY i.created_on"""),
            Map.entry("api-keys", """
                    SELECT (to_jsonb(k) - 'secret_hash') || jsonb_build_object(
                        'scopes', (SELECT jsonb_agg(s.scope) FROM api_key_scope s WHERE s.api_key_id = k.id))
                    FROM api_key k WHERE k.owner_user_id = :user ORDER BY k.created_on"""),
            Map.entry("sign-ins", """
                    SELECT to_jsonb(t) - 'token_hash' - 'session_id' FROM refresh_token t
                    WHERE t.owner_user_id = :user ORDER BY t.created_on"""),
            Map.entry("scans", """
                    SELECT to_jsonb(j) FROM ml_job j WHERE j.owner_user_id = :user ORDER BY j.created_on"""),
            Map.entry("bring-exports", """
                    SELECT to_jsonb(b) || jsonb_build_object(
                        'ingredients', (SELECT jsonb_agg(i.ingredients)
                            FROM bring_export_ingredients i WHERE i.bring_export_id = b.id))
                    FROM bring_export b WHERE b.owner_user_id = :user ORDER BY b.created_on"""),
            // Without who acted: what an administrator did to the account is about both of them.
            Map.entry("audit-log", """
                    SELECT to_jsonb(a) - 'user_id' FROM audit_log a
                    WHERE a.user_id = :user OR (a.target_type = 'USER' AND a.target_id = CAST(:user AS text))
                    ORDER BY a.at""")));

    private final JdbcClient jdbc;

    public UserDataRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Set<String> kinds() {
        return QUERIES.keySet();
    }

    /** One JSON object per row; rows are only streamed inside a transaction. To be closed. */
    public Stream<String> read(String kind, Long userId) {
        return jdbc.sql(QUERIES.get(kind)).withFetchSize(FETCH_SIZE).param("user", userId).query(String.class).stream();
    }
}
