package com.sterul.opencookbookapiserver.services.insights;

import java.util.List;

import com.sterul.opencookbookapiserver.repositories.projections.KeyCount;

/** One group of a grouped count: a host, an action, a reason. */
public record Count(String key, long count) {

    public static List<Count> of(List<KeyCount> counts) {
        return counts.stream().map(count -> new Count(count.getKey(), count.getCount())).toList();
    }
}
