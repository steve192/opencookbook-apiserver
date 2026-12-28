package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.entities.features.FeatureAudience;

/**
 * @param testers  chosen by an administrator; they have it while the audience is SELECTED
 * @param turnedOn how many accounts use it
 */
public record AdminFeatureResponse(Feature feature, FeatureAudience audience, List<Tester> testers, long turnedOn) {

    public record Tester(Long userId, String emailAddress, Instant lastActiveAt, Instant since) {
    }
}
