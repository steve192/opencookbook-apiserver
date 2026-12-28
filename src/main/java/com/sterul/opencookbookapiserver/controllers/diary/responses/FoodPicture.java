package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;

/** @param icon null shows the aisle's; so does an app that doesn't know it */
public record FoodPicture(String icon, Aisle aisle) {

    /** Null without a food. */
    static FoodPicture of(CatalogueFood food) {
        return food == null ? null : new FoodPicture(food.shoppingIcon(), food.getAisle());
    }
}
