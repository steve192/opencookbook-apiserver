package com.sterul.opencookbookapiserver.services.diary;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.function.UnaryOperator;

import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/**
 * Whether two people entered the same product. Everybody copies the same printed label, so values are equal or one of
 * them mistyped; a tolerance would only let mistakes through.
 */
final class ProductAgreement {

    /** Some convert the kJ on the label instead of copying the kcal. */
    private static final float ENERGY_TOLERANCE_KCAL = 1;

    private ProductAgreement() {
    }

    static boolean sameContent(DiaryProduct one, DiaryProduct other) {
        if (one.getCatalogueFood() != null || other.getCatalogueFood() != null) {
            return Objects.equals(one.getCatalogueFood(), other.getCatalogueFood());
        }
        return one.getUnit() == other.getUnit() && sameLabel(one.getOwnNutrients(), other.getOwnNutrients());
    }

    private static boolean sameLabel(NutrientValues one, NutrientValues other) {
        return Math.abs(one.getEnergyKcal() - other.getEnergyKcal()) <= ENERGY_TOLERANCE_KCAL
                && same(one.getFat(), other.getFat(), LabelRounding::macronutrient)
                && same(one.getCarbohydrates(), other.getCarbohydrates(), LabelRounding::macronutrient)
                && same(one.getSugar(), other.getSugar(), LabelRounding::macronutrient)
                && same(one.getProtein(), other.getProtein(), LabelRounding::macronutrient)
                && same(one.getSaturatedFat(), other.getSaturatedFat(), LabelRounding::saturatedFat)
                && same(one.getSalt(), other.getSalt(), LabelRounding::salt)
                && (one.getFibre() == null || other.getFibre() == null
                        || same(one.getFibre(), other.getFibre(), LabelRounding::macronutrient));
    }

    private static boolean same(float one, float other, UnaryOperator<BigDecimal> rounding) {
        return rounding.apply(asTyped(one)).compareTo(rounding.apply(asTyped(other))) == 0;
    }

    private static BigDecimal asTyped(float grams) {
        return new BigDecimal(Float.toString(grams));
    }
}
