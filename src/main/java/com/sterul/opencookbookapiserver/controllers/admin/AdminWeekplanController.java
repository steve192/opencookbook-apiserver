package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminWeekplanResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminWeekplanStatisticsResponse;
import com.sterul.opencookbookapiserver.services.WeekplanInsights;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(AdminPaths.BASE + "/weekplans")
@Tag(name = "Weekplans", description = "How weekplans and generated drafts are used")
public class AdminWeekplanController {

    private final WeekplanInsights insights;

    public AdminWeekplanController(WeekplanInsights insights) {
        this.insights = insights;
    }

    @Operation(summary = "Every plan holding a meal, a person's or a household's")
    @GetMapping
    public List<AdminWeekplanResponse> plans() {
        return insights.plans().stream().map(AdminWeekplanResponse::of).toList();
    }

    @Operation(summary = "What the plans hold now and how they were used recently")
    @GetMapping("/statistics")
    public AdminWeekplanStatisticsResponse statistics() {
        return AdminWeekplanStatisticsResponse.of(insights.overview());
    }
}
