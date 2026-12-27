package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeCollectionResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminRecipeCollectionStatisticsResponse;
import com.sterul.opencookbookapiserver.services.collections.CollectionInsights;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(AdminPaths.BASE + "/recipe-collections")
@Tag(name = "Recipe collections", description = "Which collections exist and how they are used")
public class AdminRecipeCollectionController {

    private final CollectionInsights insights;

    public AdminRecipeCollectionController(CollectionInsights insights) {
        this.insights = insights;
    }

    @Operation(summary = "Every collection on this instance, with who owns it")
    @GetMapping
    public List<AdminRecipeCollectionResponse> collections() {
        return insights.collections().stream().map(AdminRecipeCollectionResponse::of).toList();
    }

    @Operation(summary = "What the collections are now and how they were changed recently")
    @GetMapping("/statistics")
    public AdminRecipeCollectionStatisticsResponse statistics() {
        return AdminRecipeCollectionStatisticsResponse.of(insights.overview());
    }
}
