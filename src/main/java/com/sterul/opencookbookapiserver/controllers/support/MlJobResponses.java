package com.sterul.opencookbookapiserver.controllers.support;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.controllers.ml.responses.MlJobResponse;
import com.sterul.opencookbookapiserver.controllers.ml.responses.NutritionLabelResponse;
import com.sterul.opencookbookapiserver.controllers.ml.responses.PackageFrontResponse;
import com.sterul.opencookbookapiserver.controllers.responses.IngredientResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.services.ml.MlJobTypes;
import com.sterul.opencookbookapiserver.services.ml.MlResults;
import com.sterul.opencookbookapiserver.services.ml.ingredientscan.IngredientScanService;
import com.sterul.opencookbookapiserver.services.ml.nutritionlabel.NutritionLabelService;
import com.sterul.opencookbookapiserver.services.ml.recipeocr.RecipeOcrImportService;

/** A job with what was read from its photographs, once it is done. */
@Component
@ConditionalOnMlConfigured
public class MlJobResponses {

    private final RecipeOcrImportService recipeScans;
    private final IngredientScanService ingredientScans;
    private final NutritionLabelService nutritionLabels;

    public MlJobResponses(RecipeOcrImportService recipeScans, IngredientScanService ingredientScans,
            NutritionLabelService nutritionLabels) {
        this.recipeScans = recipeScans;
        this.ingredientScans = ingredientScans;
        this.nutritionLabels = nutritionLabels;
    }

    public MlJobResponse of(MlJob job) {
        var response = MlJobResponse.of(job);
        if (job.getStatus() == MlJobStatus.COMPLETED && job.getResult() != null) {
            switch (job.getJobType()) {
                case MlJobTypes.RECIPE_OCR -> addRecipe(response, job);
                case MlJobTypes.INGREDIENT_SCAN -> addIngredients(response, job);
                case MlJobTypes.NUTRITION_LABEL ->
                    response.setNutritionLabel(NutritionLabelResponse.of(nutritionLabels.read(job.getResult())));
                case MlJobTypes.PACKAGE_FRONT -> response.setPackageFront(
                        MlResults.read(job.getResult(), PackageFrontResponse.class).orElseThrow(MlResults::incomplete));
                default -> throw new IllegalStateException("Unknown job type " + job.getJobType());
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
