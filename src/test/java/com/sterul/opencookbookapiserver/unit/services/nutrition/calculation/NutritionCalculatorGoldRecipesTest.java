package com.sterul.opencookbookapiserver.unit.services.nutrition.calculation;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;
import com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation.EvaluationKitchen;
import com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation.GoldRecipe;

/**
 * Median energy error per serving against catalogue-data/local/gold-recipes.tsv (Chefkoch data, never committed;
 * written by fetch_gold_recipes.py). Release criterion: 20 %; the ceiling is the measured value and only goes down.
 */
class NutritionCalculatorGoldRecipesTest {

    // Measured with matcher version 4 on 40 gold recipes: 0.11. The release criteria ask for 0.20.
    private static final double MEDIAN_ERROR_CEILING = 0.12;
    private static final double MISS_WORTH_EXPLAINING = 0.5;

    @Test
    void theMedianErrorPerServingStaysWithinTheCeiling() throws IOException {
        assumeTrue(Files.exists(GoldRecipe.CHEFKOCH), "no gold recipes at " + GoldRecipe.CHEFKOCH);
        var kitchen = new EvaluationKitchen("de");

        var errors = new ArrayList<Double>();
        var report = new StringBuilder();
        for (var gold : GoldRecipe.chefkoch()) {
            var cooked = kitchen.cook(gold);
            var error = Math.abs(cooked.kcalPerServing() - gold.statedKcalPerServing()) / gold.statedKcalPerServing();
            errors.add(error);
            report.append("%s: %.0f kcal estimated, %.0f stated, %.0f %%%n".formatted(gold.id(), cooked.kcalPerServing(),
                    gold.statedKcalPerServing(), error * 100));
            if (error > MISS_WORTH_EXPLAINING) {
                cooked.lines().stream()
                        .filter(line -> line.status() != LineStatus.RESOLVED)
                        .forEach(line -> report.append("    %s: %s%n".formatted(line.status(), line.gold().text())));
            }
        }
        errors.sort(Double::compare);
        var median = errors.get(errors.size() / 2);
        System.out.println("Gold recipes, median error " + Math.round(median * 100) + " %\n" + report);

        assertTrue(median <= MEDIAN_ERROR_CEILING, "median error " + median + "\n" + report);
    }
}
