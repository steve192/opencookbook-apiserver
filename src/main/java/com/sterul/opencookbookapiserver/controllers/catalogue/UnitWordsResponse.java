package com.sterul.opencookbookapiserver.controllers.catalogue;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonValue;

/** Serialised as the bare list of words. */
public record UnitWordsResponse(@JsonValue List<String> words) {
}
