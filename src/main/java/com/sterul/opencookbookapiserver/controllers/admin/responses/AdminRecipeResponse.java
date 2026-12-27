package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.RecipeImage;
import com.sterul.opencookbookapiserver.entities.recipe.Diet;
import com.sterul.opencookbookapiserver.entities.recipe.IngredientEntry;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader;

public record AdminRecipeResponse(
        Long id,
        String title,
        Long ownerUserId,
        String ownerEmailAddress,
        int servings,
        Long preparationTime,
        Long totalTime,
        Diet recipeType,
        String recipeSource,
        int ingredientCount,
        int stepCount,
        List<String> ingredients,
        List<String> preparationSteps,
        List<String> imageUuids,
        List<String> collections,
        Instant createdOn,
        Instant lastChange,
        IngredientEntry ingredientEntry) {

    /** @param ingredientEntry how the editor last saved its ingredients; null where unknown */
    public static AdminRecipeResponse fromEntity(Recipe recipe, List<String> collections,
            IngredientEntry ingredientEntry) {
        var owner = recipe.getOwner();
        return new AdminRecipeResponse(
                recipe.getId(),
                recipe.getTitle(),
                owner == null ? null : owner.getUserId(),
                owner == null ? null : owner.getEmailAddress(),
                recipe.getServings(),
                recipe.getPreparationTime(),
                recipe.getTotalTime(),
                recipe.getRecipeType(),
                recipe.getRecipeSource(),
                recipe.getNeededIngredients().size(),
                recipe.getPreparationSteps().size(),
                recipe.getNeededIngredients().stream()
                        .map(need -> IngredientLineReader.written(need.describe(), need.getNote())).toList(),
                List.copyOf(recipe.getPreparationSteps()),
                recipe.getImages().stream().map(RecipeImage::getUuid).toList(),
                collections,
                recipe.getCreatedOn(),
                recipe.getLastChange(),
                ingredientEntry);
    }

}
