package com.sterul.opencookbookapiserver.controllers.support;

import java.util.List;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeResponse;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;

/** Recipes as administrators see them, with how the editor last typed their ingredients. */
@Component
public class AdminRecipeResponses {

    private final AuditLogService auditLog;

    public AdminRecipeResponses(AuditLogService auditLog) {
        this.auditLog = auditLog;
    }

    public AdminRecipeResponse of(Recipe recipe) {
        return of(List.of(recipe)).getFirst();
    }

    public List<AdminRecipeResponse> of(List<Recipe> recipes) {
        var entries = auditLog.ingredientEntries(recipes.stream().map(Recipe::getId).toList());
        return recipes.stream().map(recipe -> AdminRecipeResponse.fromEntity(recipe, entries.get(recipe.getId()))).toList();
    }
}
