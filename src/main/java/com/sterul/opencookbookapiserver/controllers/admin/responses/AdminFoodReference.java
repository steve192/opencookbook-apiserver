package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.SortedMap;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;

/** @param displayNames as {@link CatalogueFood#displayNames()} */
public record AdminFoodReference(Long id, String catalogueKey, SortedMap<String, String> displayNames, Float energyKcal,
        boolean retired) {

    /** Null for no food. */
    public static AdminFoodReference of(CatalogueFood food) {
        if (food == null) {
            return null;
        }
        return new AdminFoodReference(food.getId(), food.getCatalogueKey(), food.displayNames(), food.getNutrients().getEnergyKcal(),
                food.isRetired());
    }
}
