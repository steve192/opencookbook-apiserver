package com.sterul.opencookbookapiserver.services.diary;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** How the EU rounds the grams on a nutrition label. */
final class LabelRounding {

    private static final BigDecimal WHOLE_GRAMS_FROM = BigDecimal.TEN;
    private static final BigDecimal LEAST_MACRONUTRIENT = new BigDecimal("0.5");
    private static final BigDecimal LEAST_SATURATED_FAT = new BigDecimal("0.1");
    private static final BigDecimal LEAST_SALT = new BigDecimal("0.0125");

    private LabelRounding() {
    }

    /** Fat, carbohydrates, sugar, protein and fibre. */
    static BigDecimal macronutrient(BigDecimal grams) {
        return rounded(grams, LEAST_MACRONUTRIENT, WHOLE_GRAMS_FROM, 0, 1);
    }

    static BigDecimal saturatedFat(BigDecimal grams) {
        return rounded(grams, LEAST_SATURATED_FAT, WHOLE_GRAMS_FROM, 0, 1);
    }

    static BigDecimal salt(BigDecimal grams) {
        return rounded(grams, LEAST_SALT, BigDecimal.ONE, 1, 2);
    }

    private static BigDecimal rounded(BigDecimal grams, BigDecimal least, BigDecimal coarseFrom, int coarse, int fine) {
        if (grams.compareTo(least) <= 0) {
            return BigDecimal.ZERO;
        }
        return grams.setScale(grams.compareTo(coarseFrom) >= 0 ? coarse : fine, RoundingMode.HALF_UP);
    }
}
