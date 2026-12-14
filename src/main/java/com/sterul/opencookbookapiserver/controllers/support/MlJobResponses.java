package com.sterul.opencookbookapiserver.controllers.support;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.controllers.ml.responses.MlJobResponse;
import com.sterul.opencookbookapiserver.controllers.responses.IngredientResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.services.ml.MlJobTypes;
import com.sterul.opencookbookapiserver.services.ml.ingredientscan.IngredientScanService;
import com.sterul.opencookbookapiserver.services.ml.recipeocr.RecipeOcrImportService;

/** A job with what was read from its photographs, once it is done. */
@Component
@ConditionalOnMlConfigured
public class MlJobResponses {

    private final RecipeOcrImportService recipeScans;
    private final IngredientScanService ingredientScans;

    public MlJobResponses(RecipeOcrImportService recipeScans, IngredientScanService ingredientScans) {
        this.recipeScans = recipeScans;
        this.ingredientScans = ingredientScans;
    }

    public MlJobResponse of(MlJob job) {
        var response = MlJobResponse.of(job);
        if (job.getStatus() == MlJobStatus.COMPLETED && job.getResult() != null) {
            if (MlJobTypes.INGREDIENT_SCAN.equals(job.getJobType())) {
                addIngredients(response, job);
            } else {
                addRecipe(response, job);
            }
        }
        return response;
    }

    private void addRecipe(MlJobResponse response, MlJob job) {
        var result = recipeScans.read(job.getResult());
        response.setRecipe(RecipeResponse.fromEntity(recipeScans.toRecipe(result, job.getOwner())));
        response.setBlocks(result.getBlocks());
        response.setPhoto(result.getPhoto());
    }

    private void addIngredients(MlJobResponse response, MlJob job) {
        response.setIngredients(ingredientScans.recognised(job.getResult(), job.getOwner()).stream()
                .map(ingredient -> new IngredientResponse(ingredient.getId(), ingredient.getName()))
                .toList());
    }
}
