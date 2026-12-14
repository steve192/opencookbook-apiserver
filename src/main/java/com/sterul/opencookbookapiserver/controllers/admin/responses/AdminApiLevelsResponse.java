package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.ApiLevelResponse;
import com.sterul.opencookbookapiserver.services.instance.ApiLevelInsights;

/** @param inUse newest level first */
public record AdminApiLevelsResponse(ApiLevelResponse server, List<LevelInUse> inUse) {

    /** @param level null for sign ins that sent none: apps from before API levels and the admin panel */
    public record LevelInUse(Integer level, long signIns) {
    }

    public static AdminApiLevelsResponse of(List<ApiLevelInsights.LevelInUse> inUse) {
        return new AdminApiLevelsResponse(ApiLevelResponse.current(), inUse.stream()
                .map(level -> new LevelInUse(level.level(), level.signIns()))
                .toList());
    }
}
