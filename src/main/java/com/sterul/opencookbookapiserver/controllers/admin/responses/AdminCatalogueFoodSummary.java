package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.SortedMap;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.recipe.Diet;

/** @param displayNames as {@link CatalogueFood#displayNames()} */
public record AdminCatalogueFoodSummary(
        Long id,
        String catalogueKey,
        CatalogueFood.Origin origin,
        CatalogueFood.SourceType sourceType,
        String sourceName,
        SortedMap<String, String> displayNames,
        String variantOfKey,
        Float energyKcal,
        Diet dietClass,
        CatalogueFood.DietClassOrigin dietClassOrigin,
        boolean retired,
        int nameCount,
        int portionCount) {

    public static AdminCatalogueFoodSummary fromEntity(CatalogueFood food) {
        var variantOf = food.getVariantOf();
        return new AdminCatalogueFoodSummary(food.getId(), food.getCatalogueKey(), food.getOrigin(), food.getSourceType(),
                food.getSourceName(), food.displayNames(),
                variantOf == null ? null : variantOf.getCatalogueKey(), food.getNutrients().getEnergyKcal(),
                food.getDietClass(), food.getDietClassOrigin(), food.isRetired(),
                food.getNames().size(), food.getPortions().size());
    }
}
