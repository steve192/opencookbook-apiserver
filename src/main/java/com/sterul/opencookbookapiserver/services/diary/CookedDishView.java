package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.DishIngredient;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;

/**
 * A dish as somebody cooking it sees it.
 *
 * @param nutrients of the whole dish, as far as they are known
 */
public record CookedDishView(CookedDish dish, NutrientAmounts nutrients, List<Line> lines) {

    /**
     * @param written       what the recipe says for these servings; null for an added ingredient
     * @param counted       null for one left out
     * @param worthScanning whether its package may say something else than the average that counts
     */
    public record Line(DishIngredient ingredient, Written written, LineNutrition counted, boolean worthScanning) {
    }

    /**
     * @param index of the recipe's lines, from 0
     * @param grams what the amount weighs of the recipe's food; null where nobody knows
     */
    public record Written(int index, IngredientNeed need, Float amount, Double grams) {
    }
}
