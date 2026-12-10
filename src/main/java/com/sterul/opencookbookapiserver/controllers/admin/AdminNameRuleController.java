package com.sterul.opencookbookapiserver.controllers.admin;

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
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminNameRuleResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueNameRule;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping(AdminPaths.BASE + "/nutrition/name-rules")
@Tag(name = "Nutrition name rules", description = "Names never to link, or never to link to a food")
public class AdminNameRuleController extends BaseController {

    private final NameRuleService nameRules;
    private final CatalogueService catalogueService;
    private final AuditContext audit;

    public AdminNameRuleController(NameRuleService nameRules, CatalogueService catalogueService,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.nameRules = nameRules;
        this.catalogueService = catalogueService;
        this.audit = audit;
    }

    /** @param catalogueFoodId for NEVER_LINK_TO only */
    public record NameRuleRequest(@NotBlank String name, @NotNull CatalogueNameRule.Kind kind, Long catalogueFoodId) {

        @AssertTrue(message = "a food for NEVER_LINK_TO, none for the others")
        @Schema(hidden = true)
        public boolean isFoodGivenWhereNeeded() {
            return (kind == CatalogueNameRule.Kind.NEVER_LINK_TO) == (catalogueFoodId != null);
        }
    }

    @Operation(summary = "Every name rule, by name")
    @GetMapping
    public List<AdminNameRuleResponse> getRules() {
        return nameRules.getRules().stream().map(AdminNameRuleResponse::fromEntity).toList();
    }

    @Operation(summary = "Add a name rule")
    @Audited(AuditAction.ADMIN_NAME_RULE_ADDED)
    @PostMapping
    public AdminNameRuleResponse addRule(@Valid @RequestBody NameRuleRequest request) {
        var admin = getLoggedInUser();
        var rule = switch (request.kind()) {
            case NOT_A_FOOD -> nameRules.notAFood(request.name(), admin);
            case NEVER_LINK_TO -> nameRules.neverLinkTo(request.name(), catalogueService.getFood(request.catalogueFoodId()), admin);
            case KEEP_AS_WRITTEN -> nameRules.keepAsWritten(request.name(), admin);
        };
        audit.target(rule.getId());
        return AdminNameRuleResponse.fromEntity(rule);
    }

    @Operation(summary = "Delete a name rule", description = "Links made while it held stay as they are.")
    @Audited(AuditAction.ADMIN_NAME_RULE_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRule(@PathVariable Long id) {
        nameRules.deleteRule(id);
    }
}
