package com.sterul.opencookbookapiserver.controllers.collections;

import java.util.Set;

import com.sterul.opencookbookapiserver.entities.recipe.CollectionRule;
import com.sterul.opencookbookapiserver.services.collections.CollectionSettings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param rule null for a collection filled by hand */
public record RecipeCollectionRequest(
        @NotBlank @Size(max = 64) String title,
        boolean onStartPage,
        @Valid CollectionRule rule,
        @NotNull Set<String> hiddenInHouseholdIds) {

    CollectionSettings toSettings() {
        return new CollectionSettings(title, onStartPage, rule, hiddenInHouseholdIds);
    }
}
