package com.sterul.opencookbookapiserver.repositories.projections;

/** Which product an item name counts as on a list. */
public record NamedProduct(Long listId, String nameKey, String productKey) {
}
