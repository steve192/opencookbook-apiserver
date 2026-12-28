package com.sterul.opencookbookapiserver.services.diary;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.math.Medians;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;

/**
 * How much a pot weighs once its food is cooked. Whatever isn't water stays, so a food's share of water before and
 * after, both in the catalogue, says what it lost or took up.
 */
@Component
public class CookedWeights {

    private static final Set<String> COOKED_STATES = Set.of("BOILED", "STEAMED", "STEWED", "PAN_FRIED", "DEEP_FRIED",
            "BAKED", "GRILLED");
    private static final Set<String> BOILED = Set.of("BOILED");
    /** Below it a food is sold dry (rice, pasta, lentils) and is boiled before anybody eats it. */
    private static final double DRY_WATER_PER_100_G = 20;
    /**
     * Rice, pasta, pulses and grains stay below, and soak up water a recipe may not list. Meal, flakes and powders are
     * above: how much they take is up to the liquid the recipe gives them, never more.
     */
    private static final double LARGEST_SOAKING_YIELD = 4;
    private static final double LIQUID_WATER_PER_100_G = 80;
    /** Vegetables hold as much water but don't pour: their litre is mostly air. */
    private static final double LIGHTEST_LIQUID_G_PER_ML = 0.9;
    private static final double WHOLE = 100;

    private final CatalogueFoodRepository foods;

    public CookedWeights(CatalogueFoodRepository foods) {
        this.foods = foods;
    }

    /**
     * @param grams     empty while an ingredient's weight isn't known
     * @param plainFood one food in water, such as rice: its cooked version is known, so nobody has to weigh the pot
     */
    public record CookedWeight(Optional<Double> grams, boolean plainFood) {

        static final CookedWeight UNKNOWN = new CookedWeight(Optional.empty(), false);
    }

    @Transactional(readOnly = true)
    public CookedWeight of(List<LineNutrition> pot) {
        var weighed = pot.stream().filter(line -> line.grams() != null).toList();
        if (weighed.isEmpty()) {
            return CookedWeight.UNKNOWN;
        }
        var yields = yieldsOf(weighed.stream().map(CookedWeights::foodOf).collect(Collectors.toSet()));
        var filling = pot.stream().filter(line -> foodOf(line) == null || !foodOf(line).isNegligible()).toList();
        if (filling.size() == 1 && filling.getFirst().grams() != null && yields.containsKey(foodOf(filling.getFirst()))) {
            var only = filling.getFirst();
            return new CookedWeight(Optional.of(only.grams() * yields.get(foodOf(only))), true);
        }
        var weightMissing = pot.stream().anyMatch(line -> line.grams() == null && line.warns());
        return weightMissing ? CookedWeight.UNKNOWN : new CookedWeight(Optional.of(together(weighed, yields)), false);
    }

    /** What soaks takes the recipe's own liquid first, so that is counted once. */
    private static double together(List<LineNutrition> pot, Map<CatalogueFood, Double> yields) {
        var grams = 0.0;
        var liquid = 0.0;
        var soakedUp = 0.0;
        for (var line : pot) {
            var food = foodOf(line);
            var yield = yields.getOrDefault(food, 1.0);
            grams += line.grams() * Math.min(yield, 1);
            if (yield > 1 && yield <= LARGEST_SOAKING_YIELD) {
                soakedUp += line.grams() * (yield - 1);
            }
            if (isLiquid(food)) {
                liquid += line.grams();
            }
        }
        return grams + Math.max(0, soakedUp - liquid);
    }

    /** Foods without a cooked version are absent: they weigh the same after cooking. */
    private Map<CatalogueFood, Double> yieldsOf(Collection<CatalogueFood> raw) {
        var versions = foods.findAllByVariantOfIn(raw).stream().collect(Collectors.groupingBy(CatalogueFood::getVariantOf));
        var yields = new HashMap<CatalogueFood, Double>();
        versions.forEach((food, cooked) -> yieldOf(food, cooked).ifPresent(yield -> yields.put(food, yield)));
        return yields;
    }

    /** The middle of the cooked versions, as recipes don't reliably say how something is cooked. */
    private static Optional<Double> yieldOf(CatalogueFood raw, List<CatalogueFood> versions) {
        var water = raw.getWaterGPer100g();
        if (water == null) {
            return Optional.empty();
        }
        var states = water < DRY_WATER_PER_100_G ? BOILED : COOKED_STATES;
        return Medians.of(versions.stream()
                .filter(version -> !Collections.disjoint(version.getStates(), states))
                .map(CatalogueFood::getWaterGPer100g)
                .filter(cookedWater -> cookedWater != null && cookedWater < WHOLE)
                .map(cookedWater -> (WHOLE - water) / (WHOLE - cookedWater))
                .toList());
    }

    private static boolean isLiquid(CatalogueFood food) {
        return food.getWaterGPer100g() != null && food.getWaterGPer100g() >= LIQUID_WATER_PER_100_G
                && food.getDensityGPerMl() != null && food.getDensityGPerMl() >= LIGHTEST_LIQUID_G_PER_ML;
    }

    private static CatalogueFood foodOf(LineNutrition line) {
        return line.need().getIngredient().getCatalogueFood();
    }
}
