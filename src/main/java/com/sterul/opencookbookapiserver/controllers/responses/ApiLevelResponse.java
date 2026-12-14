package com.sterul.opencookbookapiserver.controllers.responses;

import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/**
 * @param level          the API level this server speaks
 * @param minClientLevel the oldest app level it still serves
 */
public record ApiLevelResponse(int level, int minClientLevel) {

    public static ApiLevelResponse current() {
        return new ApiLevelResponse(ApiLevel.newest().number(), ApiLevel.oldest().number());
    }
}
