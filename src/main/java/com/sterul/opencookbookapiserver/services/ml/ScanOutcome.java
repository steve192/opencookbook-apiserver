package com.sterul.opencookbookapiserver.services.ml;

import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

/**
 * What became of a scan: the recipe saved from it, and the areas somebody said were right.
 *
 * @param blocks in the shape corrections have
 */
public record ScanOutcome(SavedRecipe recipe, Map<String, Object> blocks) {

    public static ScanOutcome of(Recipe recipe, Map<String, Object> confirmedBlocks) {
        return new ScanOutcome(SavedRecipe.of(recipe), confirmedBlocks);
    }

    public record SavedRecipe(String title, int servings, Long preparationTime, Long totalTime,
            List<SavedIngredient> ingredients, List<String> preparationSteps) {

        private static SavedRecipe of(Recipe recipe) {
            return new SavedRecipe(recipe.getTitle(), recipe.getServings(), recipe.getPreparationTime(),
                    recipe.getTotalTime(),
                    recipe.getNeededIngredients().stream().map(SavedIngredient::of).toList(),
                    List.copyOf(recipe.getPreparationSteps()));
        }
    }

    public record SavedIngredient(Float amount, String unit, String name, String note) {

        private static SavedIngredient of(IngredientNeed need) {
            return new SavedIngredient(need.getAmount(), need.getUnit(), need.getIngredient().getName(), need.getNote());
        }
    }
}
