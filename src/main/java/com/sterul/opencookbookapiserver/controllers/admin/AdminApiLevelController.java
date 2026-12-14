package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminApiLevelsResponse;
import com.sterul.opencookbookapiserver.services.instance.ApiLevelInsights;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping(AdminPaths.BASE + "/api-levels")
@Tag(name = "API levels", description = "Which API levels the apps in use speak")
public class AdminApiLevelController {

    private final ApiLevelInsights insights;

    public AdminApiLevelController(ApiLevelInsights insights) {
        this.insights = insights;
    }

    @Operation(summary = "Sign ins used in the last days, by the API level their app sent last",
            description = "See docs/api-compatibility.md.")
    @GetMapping
    public AdminApiLevelsResponse levelsInUse(@RequestParam(defaultValue = "30") @Min(1) int days) {
        return AdminApiLevelsResponse.of(insights.levelsInUse(days));
    }
}
