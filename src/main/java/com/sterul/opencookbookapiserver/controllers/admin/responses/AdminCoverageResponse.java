package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.services.nutrition.calculation.RecipeNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.reports.CoverageReport;

public record AdminCoverageResponse(int recipeCount, Map<RecipeNutrition.Status, Long> recipesByStatus,
        long lineCount, long warningLineCount, List<AdminCountResponse> warningCauses,
        List<AdminCountResponse> namesCausingWarnings) {

    public static AdminCoverageResponse fromResult(CoverageReport.Coverage coverage) {
        return new AdminCoverageResponse(coverage.recipeCount(), coverage.recipesByStatus(), coverage.lineCount(),
                coverage.warningLineCount(), AdminCountResponse.of(coverage.warningCauses()),
                AdminCountResponse.of(coverage.namesCausingWarnings()));
    }
}
