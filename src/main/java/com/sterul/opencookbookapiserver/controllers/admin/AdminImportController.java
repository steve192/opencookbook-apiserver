package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminImportStatisticsResponse;
import com.sterul.opencookbookapiserver.services.recipeimport.RecipeImportInsights;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** The attempts themselves are the audit log's RECIPE_IMPORTED entries. */
@RestController
@RequestMapping(AdminPaths.BASE + "/imports")
@Tag(name = "Imports", description = "How recipes are imported from links and text")
public class AdminImportController {

    private final RecipeImportInsights insights;

    public AdminImportController(RecipeImportInsights insights) {
        this.insights = insights;
    }

    @Operation(summary = "How recent imports went, from where, and which recipes came from a link")
    @GetMapping("/statistics")
    public AdminImportStatisticsResponse statistics() {
        return AdminImportStatisticsResponse.of(insights.overview());
    }
}
