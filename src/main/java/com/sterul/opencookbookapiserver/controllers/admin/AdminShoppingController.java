package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminShoppingListResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminShoppingRegularResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminShoppingStatisticsResponse;
import com.sterul.opencookbookapiserver.services.shopping.ShoppingInsights;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(AdminPaths.BASE + "/shopping")
@Tag(name = "Shopping lists", description = "How shopping lists and their suggestions are used")
public class AdminShoppingController {

    private final ShoppingInsights insights;

    public AdminShoppingController(ShoppingInsights insights) {
        this.insights = insights;
    }

    @Operation(summary = "Every shopping list, with what is on it and who changed it recently")
    @GetMapping("/lists")
    public List<AdminShoppingListResponse> lists() {
        return insights.lists().stream().map(AdminShoppingListResponse::of).toList();
    }

    @Operation(summary = "Every regular item, with its rhythm and its next suggestion")
    @GetMapping("/regulars")
    public List<AdminShoppingRegularResponse> regulars() {
        return insights.regulars().stream().map(AdminShoppingRegularResponse::of).toList();
    }

    @Operation(summary = "What the lists hold now and how they were used recently")
    @GetMapping("/statistics")
    public AdminShoppingStatisticsResponse statistics() {
        return AdminShoppingStatisticsResponse.of(insights.overview());
    }
}
