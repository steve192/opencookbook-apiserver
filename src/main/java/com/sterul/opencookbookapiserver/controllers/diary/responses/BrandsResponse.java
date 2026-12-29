package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonValue;

/** Serialised as the bare list of brands. */
public record BrandsResponse(@JsonValue List<String> brands) {
}
