package com.sterul.opencookbookapiserver.unit.services.diary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.services.diary.CookedWeights;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;

class CookedWeightsTest {

    private static final CatalogueFood RICE = food("rice", 10f);
    private static final CatalogueFood SEMOLINA = food("semolina", 10f);
    private static final CatalogueFood CHICKEN = food("chicken", 75f);
    private static final CatalogueFood CREAM_CHEESE = food("cream cheese", 60f);
    private static final CatalogueFood CUCUMBER = food("cucumber", 97f);
    private static final CatalogueFood STOCK = food("stock", 98f);
    private static final CatalogueFood SALT = food("salt", 0f);

    private final CatalogueFoodRepository foods = mock(CatalogueFoodRepository.class);
    private final CookedWeights weights = new CookedWeights(foods);

    @BeforeAll
    static void describe() {
        STOCK.setDensityGPerMl(1f);
        CUCUMBER.setDensityGPerMl(0.5f);
        SALT.setNegligible(true);
    }

    @BeforeEach
    void setUp() {
        when(foods.findAllByVariantOfIn(any())).thenReturn(List.of(
                cooked(RICE, 70f, "BOILED"), cooked(RICE, 40f, "PAN_FRIED"),
                cooked(SEMOLINA, 94f, "BOILED"),
                cooked(CHICKEN, 70f, "PAN_FRIED"), cooked(CHICKEN, 50f, "GRILLED"), cooked(CHICKEN, 74f, "BOILED"),
                cooked(CHICKEN, 10f, "DRIED")));
    }

    @Test
    void foodsLoseTheMiddleOfWhatTheyLoseCookedOneWayOrAnother() {
        // Of 25 g solids per 100 g: 30 g a 100 g when fried, 50 when grilled, 26 when boiled.
        assertGrams(600 * 25 / 30.0 + 100, line(CHICKEN, 600), line(CREAM_CHEESE, 100));
    }

    @Test
    void whatRiceSoaksUpComesFromTheRecipesOwnStockFirst() {
        // 200 g of rice take up 400 g.
        assertGrams(200 + 400 + 100, line(RICE, 200), line(CREAM_CHEESE, 100));
        assertGrams(200 + 300 + 100 + 100, line(RICE, 200), line(STOCK, 300), line(CREAM_CHEESE, 100));
        assertGrams(200 + 900 + 100, line(RICE, 200), line(STOCK, 900), line(CREAM_CHEESE, 100));
    }

    @Test
    void cucumberIsNoLiquid() {
        assertGrams(200 + 400 + 300, line(RICE, 200), line(CUCUMBER, 300));
    }

    @Test
    void semolinaTakesOnlyTheLiquidTheRecipeGivesIt() {
        assertGrams(50 + 100, line(SEMOLINA, 50), line(CREAM_CHEESE, 100));
        assertGrams(50 + 500 + 100, line(SEMOLINA, 50), line(STOCK, 500), line(CREAM_CHEESE, 100));
    }

    @Test
    void oneFoodInSaltedWaterIsKnownWithoutWeighing() {
        var pot = weights.of(List.of(line(RICE, 200), line(SALT, 5), unknown(SALT, false)));
        assertTrue(pot.plainFood());
        assertEquals(600, pot.grams().orElseThrow(), 0.1);
        assertFalse(weights.of(List.of(line(CREAM_CHEESE, 200))).plainFood());
    }

    @Test
    void anIngredientWithoutAWeightLeavesNoEstimate_unlessItIsNextToNothing() {
        assertTrue(weights.of(List.of(line(CHICKEN, 600), line(RICE, 200), unknown(CREAM_CHEESE, true))).grams().isEmpty());
        assertTrue(weights.of(List.of(line(CHICKEN, 600), line(RICE, 200), unknown(CREAM_CHEESE, false))).grams().isPresent());
        assertTrue(weights.of(List.of()).grams().isEmpty());
    }

    private void assertGrams(double expected, LineNutrition... pot) {
        assertEquals(expected, weights.of(List.of(pot)).grams().orElseThrow(), 0.1);
    }

    private static LineNutrition line(CatalogueFood food, double grams) {
        return new LineNutrition(need(food), LineStatus.RESOLVED, grams, NutrientAmounts.NONE, Set.of(), false, false);
    }

    private static LineNutrition unknown(CatalogueFood food, boolean warns) {
        return new LineNutrition(need(food), LineStatus.NO_AMOUNT, null, NutrientAmounts.NONE, Set.of(), false, warns);
    }

    private static IngredientNeed need(CatalogueFood food) {
        return IngredientNeed.builder().ingredient(Ingredient.builder().name(food.getCatalogueKey()).catalogueFood(food).build()).build();
    }

    private static CatalogueFood food(String key, float water) {
        return CatalogueFood.builder().id((long) key.hashCode()).catalogueKey(key).waterGPer100g(water).build();
    }

    private static CatalogueFood cooked(CatalogueFood raw, float water, String state) {
        var version = food(raw.getCatalogueKey() + state, water);
        version.setVariantOf(raw);
        version.setStates(Set.of(state));
        return version;
    }
}
