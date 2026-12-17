package com.sterul.opencookbookapiserver.services.recipeimport;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;
import com.sterul.opencookbookapiserver.services.insights.Count;
import com.sterul.opencookbookapiserver.services.insights.Recent;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

/** How recipes are imported from links and text, for administrators; scans beside them. */
@Service
public class RecipeImportInsights {

    private static final Set<AuditAction> IMPORTS = EnumSet.of(AuditAction.RECIPE_IMPORTED);
    private static final Set<AuditOutcome> ANY = EnumSet.allOf(AuditOutcome.class);
    private static final Set<AuditOutcome> NOT_SUCCEEDED = EnumSet.of(AuditOutcome.REFUSED, AuditOutcome.FAILED);

    private final AuditStatistics auditLog;
    private final Recent recent;
    private final RecipeRepository recipes;
    private final Optional<MlJobService> scans;

    public RecipeImportInsights(AuditStatistics auditLog, Recent recent, RecipeRepository recipes,
            Optional<MlJobService> scans) {
        this.auditLog = auditLog;
        this.recent = recent;
        this.recipes = recipes;
        this.scans = scans;
    }

    /**
     * Attempts are recent; recipes with a source link are all there are, including those from before the log.
     *
     * @param saved succeeded attempts that saved a recipe; the others were only shown as a draft
     * @param unsuccessfulHosts hosts of refused or failed attempts: what to support next
     * @param scansByStatus recipe scans started recently; empty when recipe scanning is not set up
     */
    public record Overview(Map<AuditOutcome, Long> attemptsByOutcome, long saved, long drafts, List<Count> reasons,
            List<Count> inputs, List<Count> importers, long peopleImporting, List<Count> hosts,
            List<Count> unsuccessfulHosts, long recipes, long recipesWithSourceLink, List<Count> sourceHosts,
            Optional<Map<MlJobStatus, Long>> scansByStatus) {
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        return new Overview(
                auditLog.byOutcome(IMPORTS),
                auditLog.succeededWith(IMPORTS, AuditDetail.SAVED, true),
                auditLog.succeededWith(IMPORTS, AuditDetail.SAVED, false),
                auditLog.reasons(IMPORTS),
                auditLog.ranking(IMPORTS, AuditDetail.INPUT, ANY),
                auditLog.ranking(IMPORTS, AuditDetail.IMPORTER, ANY),
                auditLog.people(IMPORTS),
                auditLog.ranking(IMPORTS, AuditDetail.HOST, ANY),
                auditLog.ranking(IMPORTS, AuditDetail.HOST, NOT_SUCCEEDED),
                recipes.count(),
                recipes.countWithSourceLink(),
                Count.of(recipes.countBySourceHost(Recent.RANKED)),
                scans.map(service -> service.recipeScansByStatusSince(recent.start())));
    }
}
