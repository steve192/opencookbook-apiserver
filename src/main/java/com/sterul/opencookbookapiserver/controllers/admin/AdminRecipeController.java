package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminRecipeRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeResponse;
import com.sterul.opencookbookapiserver.controllers.support.AdminRecipeResponses;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.RecipeService.RecipeDetails;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping(AdminPaths.BASE + "/recipes")
@Tag(name = "Recipes", description = "Admin recipe api")
@Slf4j
public class AdminRecipeController {

    private final RecipeService recipeService;
    private final AdminRecipeResponses responses;

    public AdminRecipeController(RecipeService recipeService, AdminRecipeResponses responses) {
        this.recipeService = recipeService;
        this.responses = responses;
    }

    @Operation(summary = "Every recipe on this instance, with who owns it")
    @GetMapping
    public List<AdminRecipeResponse> getAll() {
        log.info("Admin: Accessing all recipes");
        return responses.of(recipeService.getAllRecipes());
    }

    @Operation(summary = "One recipe")
    @GetMapping("/{id}")
    public AdminRecipeResponse getOne(@PathVariable Long id) {
        return responses.of(recipeService.getRecipeIgnoringAccess(id));
    }

    @Operation(summary = "Correct a recipe",
            description = "Every detail given replaces the one that was there, so leaving one "
                    + "out clears it. Ingredients and images are left alone.")
    @Audited(AuditAction.ADMIN_RECIPE_UPDATED)
    @PutMapping("/{id}")
    public AdminRecipeResponse updateRecipe(@PathVariable Long id, @Valid @RequestBody AdminRecipeRequest request) {
        log.info("Admin: Updating recipe {}", id);
        var recipe = recipeService.getRecipeIgnoringAccess(id);
        var updated = recipeService.updateRecipeDetails(recipe, new RecipeDetails(
                request.getTitle(),
                request.getServings() == null ? 0 : request.getServings(),
                request.getPreparationTime(),
                request.getTotalTime(),
                request.getRecipeType(),
                request.getPreparationSteps()));
        return responses.of(updated);
    }

    @Operation(summary = "Delete a recipe", description = "Takes its images and any share of it with it.")
    @Audited(AuditAction.ADMIN_RECIPE_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRecipe(@PathVariable Long id) {
        log.info("Admin: Deleting recipe {}", id);
        recipeService.deleteRecipe(recipeService.getRecipeIgnoringAccess(id));
    }
}
