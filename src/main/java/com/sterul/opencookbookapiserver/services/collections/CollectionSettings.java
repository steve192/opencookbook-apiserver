package com.sterul.opencookbookapiserver.services.collections;

import java.util.Set;

import com.sterul.opencookbookapiserver.entities.recipe.CollectionRule;

/** @param rule null for a collection filled by hand */
public record CollectionSettings(String title, boolean onStartPage, CollectionRule rule,
        Set<String> hiddenInHouseholdIds) {
}
