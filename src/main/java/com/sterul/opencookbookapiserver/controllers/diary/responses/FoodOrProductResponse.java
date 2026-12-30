package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsProduct;

/**
 * Something to add by weight or volume.
 *
 * @param catalogueFoodId the plain food it is or is linked to
 * @param diaryFoodId     null for a plain food and for one of Open Food Facts
 * @param brand           null for a plain food, or where nobody said
 * @param nutrients       per 100 of the unit
 * @param portions        what pieces of it weigh, by unit key; none for products
 * @param portion         how people usually have it; null for a plain food, or where nobody said
 * @param lastAmount      what the reader weighed the last time they had it; null where they counted it, or never had it
 * @param origin          whose entry it is, or OPEN_FOOD_FACTS; null for a plain food
 */
public record FoodOrProductResponse(Long catalogueFoodId, Long diaryFoodId, String barcode, String brand, String name, Float packageSize,
        DiaryUnit unit, Nutrients nutrients, List<Portion> portions,
        UsualPortion portion, Float lastAmount, Origin origin, FoodPicture picture) {

    public enum Origin {
        MINE, HOUSEHOLD, EVERYBODY, OPEN_FOOD_FACTS
    }

    public record Portion(String unitKey, float grams) {
    }

    public static FoodOrProductResponse of(CatalogueFood food, String language, Float lastAmount) {
        return new FoodOrProductResponse(food.getId(), null, null, null, food.displayName(language).orElse(food.getSourceName()), null,
                DiaryUnit.GRAM, Nutrients.of(food.getNutrients()), portionsOf(food), null, lastAmount, null, FoodPicture.of(food));
    }

    public static FoodOrProductResponse of(DiaryProduct product, CookpalUser reader, Float lastAmount) {
        var linked = product.getCatalogueFood();
        return new FoodOrProductResponse(linked == null ? null : linked.getId(), product.getId(), product.getGtin(),
                product.getBrand(), product.getName(), product.getPackageSize(), product.getUnit(), Nutrients.of(product.nutrients()), List.of(),
                UsualPortion.of(product.getPortion()), lastAmount, originOf(product, reader), FoodPicture.of(linked));
    }

    public static FoodOrProductResponse of(OpenFoodFactsProduct product, Float lastAmount) {
        return new FoodOrProductResponse(null, null, product.barcode(), product.shownBrand(), product.name(), product.packageSize(),
                product.unit(), Nutrients.of(product.nutrients()), List.of(), UsualPortion.of(product.portion()), lastAmount, Origin.OPEN_FOOD_FACTS, null);
    }

    private static List<Portion> portionsOf(CatalogueFood food) {
        return food.portionsWithBase().stream().map(portion -> new Portion(portion.getUnitKey(), portion.getGrams())).toList();
    }

    private static Origin originOf(DiaryProduct product, CookpalUser reader) {
        if (product.isShared()) {
            return Origin.EVERYBODY;
        }
        return product.getOwner().getUserId().equals(reader.getUserId()) ? Origin.MINE : Origin.HOUSEHOLD;
    }
}
