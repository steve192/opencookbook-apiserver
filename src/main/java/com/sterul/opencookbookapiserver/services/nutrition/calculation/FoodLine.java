package com.sterul.opencookbookapiserver.services.nutrition.calculation;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/**
 * An amount of something to count.
 *
 * @param noteAmount what the note was written for: "about 1 kg" beside two pieces is of two
 * @param product    what was used, whose values then count; null for the ingredient's own
 */
public record FoodLine(IngredientNeed need, Float noteAmount, DiaryProduct product) {

    static FoodLine of(IngredientNeed need) {
        return new FoodLine(need, need.getAmount(), null);
    }

    /** What says how heavy a piece or a litre is, and how it cooks. A product nobody linked is still that ingredient. */
    CatalogueFood food() {
        return product == null || product.getCatalogueFood() == null
                ? need.getIngredient().getCatalogueFood() : product.getCatalogueFood();
    }

    /** What is in the packages, as a can of a product is as big as its label says. */
    FoodLine inPackages() {
        var contents = IngredientNeed.builder().ingredient(need.getIngredient()).amount(need.getAmount() * product.getPackageSize())
                .unit(product.getUnit() == DiaryUnit.MILLILITRE ? "ml" : "g").build();
        return new FoodLine(contents, null, product);
    }

    boolean hasKnownPackage() {
        return product != null && product.getPackageSize() != null && need.getAmount() != null;
    }

    NutrientValues valuesPer100g() {
        if (product == null || product.getCatalogueFood() != null) {
            return food().getNutrients();
        }
        var density = food() == null ? null : food().densityOrOfBase();
        return product.getUnit() == DiaryUnit.MILLILITRE && density != null
                ? product.getOwnNutrients().scaledBy(1 / density) : product.getOwnNutrients();
    }
}
