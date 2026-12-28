package com.sterul.opencookbookapiserver.repositories.projections;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

/** A recipe on a day it was cooked. */
public record RecipeOnDay(Recipe recipe, LocalDate day) {
}
