package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.services.recipeimport.RecipeImportInsights;

public record AdminImportStatisticsResponse(Map<AuditOutcome, Long> attemptsByOutcome, long saved, long drafts,
        List<AdminCountResponse> reasons, List<AdminCountResponse> inputs, List<AdminCountResponse> importers,
        long peopleImporting, List<AdminCountResponse> hosts, List<AdminCountResponse> unsuccessfulHosts, long recipes,
        long recipesWithSourceLink, List<AdminCountResponse> sourceHosts, Map<MlJobStatus, Long> scansByStatus) {

    public static AdminImportStatisticsResponse of(RecipeImportInsights.Overview overview) {
        return new AdminImportStatisticsResponse(overview.attemptsByOutcome(), overview.saved(), overview.drafts(),
                AdminCountResponse.of(overview.reasons()), AdminCountResponse.of(overview.inputs()),
                AdminCountResponse.of(overview.importers()), overview.peopleImporting(),
                AdminCountResponse.of(overview.hosts()), AdminCountResponse.of(overview.unsuccessfulHosts()),
                overview.recipes(), overview.recipesWithSourceLink(), AdminCountResponse.of(overview.sourceHosts()),
                overview.scansByStatus().orElse(null));
    }
}
