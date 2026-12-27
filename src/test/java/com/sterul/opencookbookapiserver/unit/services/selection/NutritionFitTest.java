package com.sterul.opencookbookapiserver.unit.services.selection;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.entities.nutrition.NutritionQuality;
import com.sterul.opencookbookapiserver.entities.nutrition.RecipeNutritionSummary;
import com.sterul.opencookbookapiserver.entities.recipe.MacroStyle;
import com.sterul.opencookbookapiserver.services.selection.NutritionFit;

/** The nutrition judgements suggestion and planning share. */
class NutritionFitTest {

    private static RecipeNutritionSummary perServing(NutritionQuality quality, float kcal, float carbs, float fat,
            float protein) {
        return RecipeNutritionSummary.builder().quality(quality)
                .perServing(NutrientValues.builder().energyKcal(kcal).carbohydrates(carbs).fat(fat).protein(protein).build())
                .build();
    }

    @Test
    void kcalOnTargetFitsFullyAndDoubleTheTargetNotAtAll() {
        assertThat(NutritionFit.kcal(perServing(NutritionQuality.COMPLETE, 500, 0, 0, 0), 500)).contains(1.0);
        assertThat(NutritionFit.kcal(perServing(NutritionQuality.COMPLETE, 1000, 0, 0, 0), 500)).contains(0.0);
    }

    /** A recipe whose nutrition cannot be read is not judged on a guess. */
    @Test
    void unreadableNutritionIsNotJudged() {
        var unavailable = perServing(NutritionQuality.UNAVAILABLE, 500, 50, 10, 20);

        assertThat(NutritionFit.kcal(unavailable, 500)).isEmpty();
        assertThat(NutritionFit.isOfStyle(unavailable, MacroStyle.LOW_CARB)).isEmpty();
        assertThat(NutritionFit.kcal(null, 500)).isEmpty();
        assertThat(NutritionFit.isOfStyle(null, MacroStyle.LOW_CARB)).isEmpty();
    }

    /** The last gram that still counts, and the first that does not. */
    @ParameterizedTest
    @CsvSource({
            "LOW_CARB, 26, 0, 74, true",
            "LOW_CARB, 27, 0, 73, false",
            "LOW_FAT, 63, 12, 0, true",
            "LOW_FAT, 62, 12, 0, false",
            "HIGH_PROTEIN, 80, 0, 20, true",
            "HIGH_PROTEIN, 81, 0, 19, false"})
    void aStyleIsAShareOfTheEnergy(MacroStyle style, float carbs, float fat, float protein, boolean fits) {
        assertThat(NutritionFit.isOfStyle(perServing(NutritionQuality.COMPLETE, 400, carbs, fat, protein), style))
                .contains(fits);
    }

    @Test
    void aStyleIsOnlyJudgedByCompleteNutrition() {
        assertThat(NutritionFit.isOfStyle(perServing(NutritionQuality.INCOMPLETE, 400, 0, 20, 40), MacroStyle.LOW_CARB))
                .isEmpty();
    }

    @Test
    void aBalancedStyleAsksForNothing() {
        assertThat(NutritionFit.isOfStyle(perServing(NutritionQuality.COMPLETE, 400, 40, 10, 20), MacroStyle.BALANCED))
                .isEmpty();
    }
}
