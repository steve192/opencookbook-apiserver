package com.sterul.opencookbookapiserver.controllers.admin.requests;

import com.sterul.opencookbookapiserver.entities.features.FeatureAudience;

import jakarta.validation.constraints.NotNull;

public record AdminFeatureAudienceRequest(@NotNull FeatureAudience audience) {
}
