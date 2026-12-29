package com.sterul.opencookbookapiserver.controllers.diary;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.diary.requests.KitchenPotRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.KitchenPotResponse;
import com.sterul.opencookbookapiserver.controllers.support.PlanScopes;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.diary.KitchenPots;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(DiaryPaths.BASE + "/pots")
@Tag(name = "Food diary")
public class KitchenPotController extends DiaryControllerBase {

    private final KitchenPots pots;
    private final PlanScopes planScopes;
    private final AuditContext audit;

    public KitchenPotController(KitchenPots pots, PlanScopes planScopes, AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.pots = pots;
        this.planScopes = planScopes;
        this.audit = audit;
    }

    @Operation(summary = "The pots you and your household cook in, and what they weigh empty")
    @GetMapping
    public List<KitchenPotResponse> getAll() {
        var user = getDiaryKeeper();
        return pots.of(user, planScopes.allVisibleTo(user)).stream().map(KitchenPotResponse::of).toList();
    }

    @Operation(summary = "Add a pot")
    @Audited(AuditAction.DIARY_POT_ADDED)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public KitchenPotResponse add(@Valid @RequestBody KitchenPotRequest request) {
        var user = getDiaryKeeper();
        var pot = pots.add(request.name(), request.grams(), user, planScopes.allVisibleTo(user));
        audit.target(pot.getId());
        return KitchenPotResponse.of(pot);
    }

    @Operation(summary = "Delete a pot")
    @Audited(AuditAction.DIARY_POT_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        var user = getDiaryKeeper();
        pots.delete(id, user, planScopes.allVisibleTo(user));
    }
}
