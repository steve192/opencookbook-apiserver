package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminIngredientResponse;
import com.sterul.opencookbookapiserver.controllers.catalogue.IngredientLinkRequest;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.catalogue.linking.IngredientLinkService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(AdminPaths.BASE + "/ingredients")
@Tag(name = "Ingredients", description = "Admin ingredient api")
public class AdminIngredientLinkController {

    private final IngredientLinkService linkService;

    public AdminIngredientLinkController(IngredientLinkService linkService) {
        this.linkService = linkService;
    }

    @Operation(summary = "Say what an ingredient is", description = "Automatic matching never overrides it.")
    @Audited(AuditAction.ADMIN_INGREDIENT_LINKED)
    @PutMapping("/{id}/link")
    public AdminIngredientResponse link(@PathVariable Long id, @Valid @RequestBody IngredientLinkRequest request) {
        var ingredient = request.isExcluded()
                ? linkService.excludeByAdmin(id)
                : linkService.linkByAdmin(id, request.catalogueFoodId());
        return AdminIngredientResponse.fromEntity(ingredient);
    }
}
