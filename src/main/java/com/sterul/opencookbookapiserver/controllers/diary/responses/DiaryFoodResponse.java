package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;

/**
 * Something to add by weight or volume.
 *
 * @param catalogueFoodId the plain food it is or is linked to
 * @param diaryFoodId     null for a plain food
 * @param nutrients       per 100 of the unit
 * @param portions        what pieces of it weigh, by unit key; none for products
 * @param origin          whose entry it is; null for a plain food
 */
public record DiaryFoodResponse(Long catalogueFoodId, Long diaryFoodId, String barcode, String name, Float packageSize,
        DiaryUnit unit, Nutrients nutrients, List<Portion> portions, Origin origin, FoodPicture picture) {

    public enum Origin {
        MINE, HOUSEHOLD, EVERYBODY
    }

    public record Portion(String unitKey, float grams) {
    }

    public static DiaryFoodResponse of(CatalogueFood food, String language) {
        return new DiaryFoodResponse(food.getId(), null, null, food.displayName(language).orElse(food.getSourceName()), null,
                DiaryUnit.GRAM, Nutrients.of(food.getNutrients()), portionsOf(food), null, FoodPicture.of(food));
    }

    public static DiaryFoodResponse of(DiaryFood food, CookpalUser reader) {
        var linked = food.getCatalogueFood();
        return new DiaryFoodResponse(linked == null ? null : linked.getId(), food.getId(), food.getGtin(), food.getName(),
                food.getPackageSize(), food.getUnit(), Nutrients.of(food.nutrients()), List.of(), originOf(food, reader),
                FoodPicture.of(linked));
    }

    private static List<Portion> portionsOf(CatalogueFood food) {
        return food.getPortions().stream().map(portion -> new Portion(portion.getUnitKey(), portion.getGrams())).toList();
    }

    private static Origin originOf(DiaryFood food, CookpalUser reader) {
        if (food.isShared()) {
            return Origin.EVERYBODY;
        }
        return food.getOwner().getUserId().equals(reader.getUserId()) ? Origin.MINE : Origin.HOUSEHOLD;
    }
}
