package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.services.insights.Count;

/** One entry of a ranking or a breakdown: a host, an action, a reason, and how often. */
public record AdminCountResponse(String key, long count) {

    public static List<AdminCountResponse> of(List<Count> counts) {
        return counts.stream().map(count -> new AdminCountResponse(count.key(), count.count())).toList();
    }
}
