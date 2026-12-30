package com.sterul.opencookbookapiserver.controllers.ml.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.IngredientResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.services.ml.recipeocr.RecipeOcrResult;

import lombok.Builder;
import lombok.Data;

/** How a machine learning job looks to the app. */
@Data
@Builder
public class MlJobResponse {

    private String id;
    private String jobType;
    private MlJobStatus status;

    /** The recipe that was read, once the job is done. */
    private RecipeResponse recipe;

    /** Where each kind of content was found on the photograph. */
    private RecipeOcrResult.Blocks blocks;

    /** What is wrong with the photograph, where anything is. */
    private RecipeOcrResult.Photo photo;

    /** The caller's own ingredients that were recognised, once an ingredient scan is done. */
    private List<IngredientResponse> ingredients;

    /** What was read off a package, once a scan of its nutrition table is done. */
    private NutritionLabelResponse nutritionLabel;

    /** The brand and name of a product, once a scan of the front of its package is done. */
    private PackageFrontResponse packageFront;

    /** How many scans are ahead of this one, while it is still waiting. */
    private Integer queuePosition;

    /** Whether the scan is reading handwriting right now, which takes longer than print. */
    private boolean readingHandwriting;

    private Error error;

    /**
     * Why a scan did not finish.
     *
     * The code alone, because the subsystem's own wording is written for whoever operates it -
     * the app has its own for each code, and an administrator sees the original.
     */
    @Data
    @Builder
    public static class Error {
        private String code;
        private boolean retryable;
    }

    /** Without anything that was read; see MlJobResponses. */
    public static MlJobResponse of(MlJob job) {
        return MlJobResponse.builder()
                .id(job.getId())
                .jobType(job.getJobType())
                .status(job.getStatus())
                .queuePosition(job.getQueuePosition())
                .readingHandwriting(job.isReadingHandwriting())
                .error(errorOf(job))
                .build();
    }

    private static Error errorOf(MlJob job) {
        if (job.getErrorCode() == null) {
            return null;
        }
        return Error.builder()
                .code(job.getErrorCode())
                .retryable(job.isErrorRetryable())
                .build();
    }
}
