package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRelinkProposalResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRelinkRunResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.catalogue.IngredientRelinkProposal;
import com.sterul.opencookbookapiserver.entities.catalogue.IngredientRelinkRun;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.controllers.support.AdminRecipeResponses;
import com.sterul.opencookbookapiserver.services.catalogue.relinking.RelinkService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping(AdminPaths.BASE + "/nutrition/relink-runs")
@Tag(name = "Nutrition relinking", description = "Relink runs: preview, decide, apply, revert")
public class AdminRelinkController extends BaseController {

    private final RelinkService relinkService;
    private final AuditContext audit;
    private final AdminRecipeResponses recipeResponses;

    public AdminRelinkController(RelinkService relinkService,
            SignedInUserService signedInUser, AuditContext audit, AdminRecipeResponses recipeResponses) {
        super(signedInUser);
        this.relinkService = relinkService;
        this.audit = audit;
        this.recipeResponses = recipeResponses;
    }

    /** @param belowConfidence for AUTOMATIC_BELOW_CONFIDENCE only */
    public record PreviewRequest(@NotNull IngredientRelinkRun.Scope scope, @DecimalMin("0") @DecimalMax("1") Float belowConfidence) {
    }

    /** @param remember for rejections: never propose this food for this name again, or never read these lines otherwise */
    public record DecisionRequest(@NotEmpty List<Long> proposalIds, @NotNull IngredientRelinkProposal.Decision decision,
            boolean remember) {
    }

    @Operation(summary = "Every relink run, the latest first")
    @GetMapping
    public List<AdminRelinkRunResponse> getRuns() {
        return relinkService.getRuns().stream().map(AdminRelinkRunResponse::fromEntity).toList();
    }

    @Operation(summary = "Preview a relink run",
            description = "Proposes links for every name in scope, or other names and notes for recipe lines; changes nothing.")
    @Audited(AuditAction.ADMIN_RELINK_RUN_STARTED)
    @PostMapping
    public AdminRelinkRunResponse preview(@Valid @RequestBody PreviewRequest request) {
        var run = relinkService.preview(new RelinkService.Scope(request.scope(), request.belowConfidence()),
                getLoggedInUser());
        audit.target(run.getId());
        return AdminRelinkRunResponse.fromEntity(run);
    }

    @Operation(summary = "One relink run")
    @GetMapping("/{id}")
    public AdminRelinkRunResponse getRun(@PathVariable Long id) {
        return AdminRelinkRunResponse.fromEntity(relinkService.getRun(id));
    }

    @Operation(summary = "The proposals of a relink run")
    @GetMapping("/{id}/proposals")
    public List<AdminRelinkProposalResponse> getProposals(@PathVariable Long id) {
        return relinkService.getProposals(id).stream().map(AdminRelinkProposalResponse::fromEntity).toList();
    }

    @Operation(summary = "Decide proposals of a previewed run", description = "A remembered rejection becomes a name rule.")
    @Audited(AuditAction.ADMIN_RELINK_DECIDED)
    @PostMapping("/{id}/decisions")
    public List<AdminRelinkProposalResponse> decide(@PathVariable Long id, @Valid @RequestBody DecisionRequest request) {
        return relinkService.decide(id, request.proposalIds(), request.decision(), request.remember(), getLoggedInUser()).stream()
                .map(AdminRelinkProposalResponse::fromEntity).toList();
    }

    @Operation(summary = "Some recipes a proposal affects")
    @GetMapping("/{id}/proposals/{proposalId}/recipes")
    public List<AdminRecipeResponse> getSampleRecipes(@PathVariable Long id, @PathVariable Long proposalId) {
        return recipeResponses.of(relinkService.sampleRecipes(id, proposalId));
    }

    @Operation(summary = "Apply the accepted proposals", description = "Ingredients and lines changed since the preview are skipped.")
    @Audited(AuditAction.ADMIN_RELINK_RUN_APPLIED)
    @PostMapping("/{id}/apply")
    public AdminRelinkRunResponse apply(@PathVariable Long id) {
        return AdminRelinkRunResponse.fromEntity(relinkService.apply(id));
    }

    @Operation(summary = "Revert an applied run",
            description = "Only ingredients the run was the last to link are restored, and lines still as the run left them.")
    @Audited(AuditAction.ADMIN_RELINK_RUN_REVERTED)
    @PostMapping("/{id}/revert")
    public AdminRelinkRunResponse revert(@PathVariable Long id) {
        return AdminRelinkRunResponse.fromEntity(relinkService.revert(id));
    }

    @Operation(summary = "Discard a previewed run")
    @Audited(AuditAction.ADMIN_RELINK_RUN_DISCARDED)
    @PostMapping("/{id}/discard")
    public AdminRelinkRunResponse discard(@PathVariable Long id) {
        return AdminRelinkRunResponse.fromEntity(relinkService.discard(id));
    }
}
