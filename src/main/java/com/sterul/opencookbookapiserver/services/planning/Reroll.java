package com.sterul.opencookbookapiserver.services.planning;

/** The recipe the cook passed over in one slot, and why: the replacement steers clear of that. */
public record Reroll(Long rejectedRecipeId, RerollReason reason) {
}
