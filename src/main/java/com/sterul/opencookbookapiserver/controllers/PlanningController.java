package com.sterul.opencookbookapiserver.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.requests.PlanDraftRequest;
import com.sterul.opencookbookapiserver.controllers.requests.PlanningProfileRequest;
import com.sterul.opencookbookapiserver.controllers.responses.PlanDraftResponse;
import com.sterul.opencookbookapiserver.controllers.responses.PlanningProfileResponse;
import com.sterul.opencookbookapiserver.controllers.support.PlanScopes;
import com.sterul.opencookbookapiserver.controllers.support.RecipeResponses;
import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.planning.PlanDraft;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.planning.PlanDraftService;
import com.sterul.opencookbookapiserver.services.planning.PlanningProfileService;
import com.sterul.opencookbookapiserver.services.planning.RerollReason;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/planning")
@Tag(name = "Weekplan generation", description = "Planning profiles, and proposed weeks generated from them")
public class PlanningController extends BaseController {

    private final PlanningProfileService profileService;
    private final PlanDraftService draftService;
    private final RecipeResponses recipeResponses;
    private final PlanScopes planScopes;
    private final AuditContext audit;

    public PlanningController(PlanningProfileService profileService, PlanDraftService draftService,
            RecipeResponses recipeResponses, PlanScopes planScopes,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.profileService = profileService;
        this.draftService = draftService;
        this.recipeResponses = recipeResponses;
        this.planScopes = planScopes;
        this.audit = audit;
    }

    public record LockRequest(@NotNull Boolean locked) {
    }

    /** @param reason why the recipe was passed over; null for simply something else */
    public record RerollRequest(RerollReason reason) {
    }

    @Operation(summary = "The caller's planning profiles")
    @GetMapping("/profiles")
    public List<PlanningProfileResponse> getProfiles(@RequestParam(required = false) String household) {
        return profileService.getProfiles(planScope(household)).stream().map(PlanningProfileResponse::fromEntity).toList();
    }

    @Operation(summary = "One planning profile")
    @GetMapping("/profiles/{id}")
    public PlanningProfileResponse getProfile(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        return PlanningProfileResponse.fromEntity(profileService.getProfile(id, planScope(household)));
    }

    @Operation(summary = "Save the answers of the weekplan wizard", description = "The first profile becomes the default.")
    @Audited(AuditAction.PLANNING_PROFILE_CREATED)
    @PostMapping("/profiles")
    public PlanningProfileResponse createProfile(@Valid @RequestBody PlanningProfileRequest request,
            @RequestParam(required = false) String household) {
        var created = profileService.create(planScope(household), request.toProfile());
        audit.target(created.getId());
        return PlanningProfileResponse.fromEntity(created);
    }

    @Operation(summary = "Change a planning profile")
    @Audited(AuditAction.PLANNING_PROFILE_UPDATED)
    @PutMapping("/profiles/{id}")
    public PlanningProfileResponse updateProfile(@PathVariable Long id, @Valid @RequestBody PlanningProfileRequest request,
            @RequestParam(required = false) String household) {
        return PlanningProfileResponse.fromEntity(profileService.update(id, planScope(household), request.toProfile()));
    }

    @Operation(summary = "Delete a planning profile", description = "Drafts made from it can no longer be adjusted.")
    @Audited(AuditAction.PLANNING_PROFILE_DELETED)
    @DeleteMapping("/profiles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProfile(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        profileService.delete(id, planScope(household));
    }

    @Operation(summary = "Propose a week",
            description = "Generates a draft from a profile. Nothing reaches the weekplan until the draft is accepted.")
    @Audited(AuditAction.PLAN_DRAFT_GENERATED)
    @PostMapping("/drafts")
    public PlanDraftResponse generate(@Valid @RequestBody PlanDraftRequest request,
            @RequestParam(required = false) String household) {
        audit.put(AuditDetail.DAYS, request.daysOrWeek());
        var generated = draftService.generate(planScope(household), request.profileId(),
                request.startDate(), request.daysOrWeek(), request.skippedOrNone());
        audit.target(generated.getId());
        return draft(generated);
    }

    @Operation(summary = "One proposed week")
    @GetMapping("/drafts/{id}")
    public PlanDraftResponse getDraft(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        return draft(draftService.getDraft(id, planScope(household)));
    }

    @Operation(summary = "Something else for one meal",
            description = "Never the recipe the meal had. A reason steers the replacement away from what put the "
                    + "cook off: a different main food, less work, or fewer of the same ingredients.")
    @Audited(AuditAction.PLAN_DRAFT_SLOT_REROLLED)
    @PostMapping("/drafts/{id}/slots/{slotId}/reroll")
    public PlanDraftResponse reroll(@PathVariable Long id, @PathVariable Long slotId,
            @RequestParam(required = false) String household,
            @RequestBody(required = false) RerollRequest request) {
        var reason = request == null ? null : request.reason();
        return draft(draftService.reroll(planScope(household), id, slotId, reason));
    }

    @Operation(summary = "Keep or release a meal", description = "A locked meal stays as it is when the week is drawn again.")
    @Audited(AuditAction.PLAN_DRAFT_SLOT_LOCKED)
    @PostMapping("/drafts/{id}/slots/{slotId}/lock")
    public PlanDraftResponse lock(@PathVariable Long id, @PathVariable Long slotId, @Valid @RequestBody LockRequest request,
            @RequestParam(required = false) String household) {
        return draft(draftService.setLocked(planScope(household), id, slotId, request.locked()));
    }

    @Operation(summary = "Turn a meal into a gap, or a gap into a meal",
            description = "A gap is left to the cook - for the meals nobody keeps in a cookbook.")
    @Audited(AuditAction.PLAN_DRAFT_GAP_TOGGLED)
    @PostMapping("/drafts/{id}/slots/{slotId}/toggle-gap")
    public PlanDraftResponse toggleGap(@PathVariable Long id, @PathVariable Long slotId,
            @RequestParam(required = false) String household) {
        return draft(draftService.toggleGap(planScope(household), id, slotId));
    }

    @Operation(summary = "Draw every meal that is not locked again")
    @Audited(AuditAction.PLAN_DRAFT_REROLLED)
    @PostMapping("/drafts/{id}/reroll")
    public PlanDraftResponse rerollAll(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        return draft(draftService.rerollAll(planScope(household), id));
    }

    @Operation(summary = "Write the week into the weekplan",
            description = "Adds the meals to each day in the order of the day; meals planned by hand stay. Gaps are "
                    + "not written.")
    @Audited(AuditAction.PLAN_DRAFT_ACCEPTED)
    @PostMapping("/drafts/{id}/accept")
    public PlanDraftResponse accept(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        return draft(draftService.accept(planScope(household), id));
    }

    @Operation(summary = "Throw a proposed week away")
    @Audited(AuditAction.PLAN_DRAFT_DISCARDED)
    @DeleteMapping("/drafts/{id}")
    public PlanDraftResponse discard(@PathVariable Long id,
            @RequestParam(required = false) String household) {
        return draft(draftService.discard(planScope(household), id));
    }

    private PlanScope planScope(String household) {
        return planScopes.of(getLoggedInUser(), household);
    }

    private PlanDraftResponse draft(PlanDraft draft) {
        return PlanDraftResponse.fromEntity(draft, recipeResponses::of);
    }
}
