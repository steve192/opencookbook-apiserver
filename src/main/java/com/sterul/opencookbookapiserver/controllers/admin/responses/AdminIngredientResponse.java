package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.services.languages.UserLanguages;

/** @param catalogueFoodName in the owner's language */
public record AdminIngredientResponse(
        Long id,
        String name,
        Long ownerUserId,
        String ownerEmailAddress,
        Long catalogueFoodId,
        String catalogueFoodKey,
        String catalogueFoodName,
        Ingredient.LinkSource linkSource,
        Float linkConfidence,
        Integer linkMatcherVersion,
        Instant linkedAt,
        boolean excludedFromNutrition,
        Instant createdOn,
        Instant lastChange) {

    public static AdminIngredientResponse fromEntity(Ingredient ingredient) {
        var owner = ingredient.getOwner();
        var food = ingredient.getCatalogueFood();
        var ownerLanguage = owner.getLanguage() == null ? UserLanguages.DEFAULT.getLanguage() : owner.getLanguage();
        return new AdminIngredientResponse(
                ingredient.getId(),
                ingredient.getName(),
                owner.getUserId(),
                owner.getEmailAddress(),
                food == null ? null : food.getId(),
                food == null ? null : food.getCatalogueKey(),
                food == null ? null : food.displayName(ownerLanguage).orElse(food.getSourceName()),
                ingredient.getLinkSource(),
                ingredient.getLinkConfidence(),
                ingredient.getLinkMatcherVersion(),
                ingredient.getLinkedAt(),
                ingredient.isExcludedFromNutrition(),
                ingredient.getCreatedOn(),
                ingredient.getLastChange());
    }
}
