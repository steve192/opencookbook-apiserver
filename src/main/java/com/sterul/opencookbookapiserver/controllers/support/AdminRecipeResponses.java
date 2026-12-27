package com.sterul.opencookbookapiserver.controllers.support;

import java.util.List;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeResponse;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;
import com.sterul.opencookbookapiserver.services.collections.RecipeCollectionService;

/** Recipes as administrators see them, with how the editor last typed their ingredients. */
@Component
public class AdminRecipeResponses {

    private final AuditLogService auditLog;
    private final RecipeCollectionService collections;

    public AdminRecipeResponses(AuditLogService auditLog, RecipeCollectionService collections) {
        this.auditLog = auditLog;
        this.collections = collections;
    }

    public AdminRecipeResponse of(Recipe recipe) {
        return of(List.of(recipe)).getFirst();
    }

    public List<AdminRecipeResponse> of(List<Recipe> recipes) {
        var ids = recipes.stream().map(Recipe::getId).toList();
        var entries = auditLog.ingredientEntries(ids);
        var titles = collections.titlesByRecipe(ids);
        return recipes.stream().map(recipe -> AdminRecipeResponse.fromEntity(recipe,
                titles.getOrDefault(recipe.getId(), List.of()), entries.get(recipe.getId()))).toList();
    }
}
