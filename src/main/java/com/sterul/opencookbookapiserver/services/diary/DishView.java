package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;
import java.util.Optional;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.RecipeNutrition;

/**
 * A dish, as somebody adding a portion of it sees it.
 *
 * @param dish         not stored where nobody weighed or tracked it
 * @param pots         the first one holds whatever has no pot of its own
 * @param lastServings what this person had of it last, by eye; null the first time
 * @param members      the others a plate can be filled for
 */
public record DishView(CookedDish dish, RecipeNutrition.Status status, List<Pot> pots, Float lastServings,
        List<CookpalUser> members) {

    /**
     * @param nutrients of all the pot holds
     * @param grams     of the finished food; null where nothing says how heavy it is, and so is its source
     */
    public record Pot(List<Ingredient> ingredients, NutrientAmounts nutrients, Double grams, WeightSource source) {

        /** Empty where the pot's weight isn't known. */
        Optional<NutrientAmounts> in(double portionGrams) {
            return grams == null ? Optional.empty() : Optional.of(nutrients.dividedBy(grams / portionGrams));
        }
    }
}
