package com.sterul.opencookbookapiserver.repositories.projections;

/** @param bytes including the table's indexes */
public record TableSize(String name, long bytes) {
}
