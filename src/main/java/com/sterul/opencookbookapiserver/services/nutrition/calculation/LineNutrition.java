package com.sterul.opencookbookapiserver.services.nutrition.calculation;

import java.util.Set;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;

/**
 * @param food  what it counts as; null where nothing says
 * @param grams null unless resolved
 * @param warns whether the line may change the recipe's values noticeably
 */
public record LineNutrition(IngredientNeed need, CatalogueFood food, LineStatus status, Double grams, NutrientAmounts values,
        Set<LineFlag> flags, boolean ownPortion, boolean warns) {

    public LineNutrition {
        flags = Set.copyOf(flags);
    }

    public LineNutrition times(double factor) {
        return new LineNutrition(need, food, status, grams == null ? null : grams * factor, values.dividedBy(1 / factor), flags,
                ownPortion, warns);
    }

    LineNutrition warning(boolean warning) {
        return new LineNutrition(need, food, status, grams, values, flags, ownPortion, warning);
    }
}
