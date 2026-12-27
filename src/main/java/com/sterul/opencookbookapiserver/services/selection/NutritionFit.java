package com.sterul.opencookbookapiserver.services.selection;

import java.util.Optional;

import com.sterul.opencookbookapiserver.entities.nutrition.NutritionQuality;
import com.sterul.opencookbookapiserver.entities.nutrition.RecipeNutritionSummary;
import com.sterul.opencookbookapiserver.entities.recipe.MacroStyle;

/**
 * How well a recipe's nutrition suits what a cook asked for. Empty where it cannot be judged: a
 * recipe whose nutrition cannot be read is not judged on a guess.
 */
public final class NutritionFit {

    // Atwater factors: the energy a gram of each macronutrient carries.
    private static final double KCAL_PER_GRAM_CARBOHYDRATES = 4;
    private static final double KCAL_PER_GRAM_FAT = 9;
    private static final double KCAL_PER_GRAM_PROTEIN = 4;

    // Shares of the energy. The app's search uses the same.
    private static final double LOW_CARB_MOST_CARBOHYDRATES = 0.26;
    private static final double LOW_FAT_MOST_FAT = 0.3;
    private static final double HIGH_PROTEIN_LEAST_PROTEIN = 0.2;

    private NutritionFit() {
    }

    /** From 0 to 1, judged relative to the target, so being 100 kcal out matters more for a snack than for a dinner. */
    public static Optional<Double> kcal(RecipeNutritionSummary nutrition, double target) {
        if (!isReadable(nutrition) || target <= 0 || nutrition.getPerServing().getEnergyKcal() == null) {
            return Optional.empty();
        }
        var missBy = Math.min(1, Math.abs(nutrition.getPerServing().getEnergyKcal() - target) / target);
        return Optional.of(1 - missBy);
    }

    /**
     * Whether the energy is split between the macronutrients the way the style asks for; a balanced one asks for
     * nothing. Only for complete nutrition, as anything missing shifts the shares.
     */
    public static Optional<Boolean> isOfStyle(RecipeNutritionSummary nutrition, MacroStyle style) {
        if (style == null || nutrition == null || nutrition.getQuality() != NutritionQuality.COMPLETE) {
            return Optional.empty();
        }
        var values = nutrition.getPerServing();
        var carbohydrates = orZero(values.getCarbohydrates()) * KCAL_PER_GRAM_CARBOHYDRATES;
        var fat = orZero(values.getFat()) * KCAL_PER_GRAM_FAT;
        var protein = orZero(values.getProtein()) * KCAL_PER_GRAM_PROTEIN;
        var total = carbohydrates + fat + protein;
        if (total <= 0) {
            return Optional.empty();
        }
        return switch (style) {
            case LOW_CARB -> Optional.of(carbohydrates <= LOW_CARB_MOST_CARBOHYDRATES * total);
            case LOW_FAT -> Optional.of(fat <= LOW_FAT_MOST_FAT * total);
            case HIGH_PROTEIN -> Optional.of(protein >= HIGH_PROTEIN_LEAST_PROTEIN * total);
            case BALANCED -> Optional.empty();
        };
    }

    private static boolean isReadable(RecipeNutritionSummary nutrition) {
        return nutrition != null && nutrition.getQuality() != NutritionQuality.UNAVAILABLE;
    }

    private static double orZero(Float grams) {
        return grams == null ? 0 : grams;
    }
}
