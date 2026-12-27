package com.sterul.opencookbookapiserver.controllers.requests;

import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

import jakarta.validation.constraints.Size;

/** @param note blank or absent removes it */
public record RecipeNoteRequest(@Size(max = Recipe.MAX_NOTE_LENGTH) String note) {
}
