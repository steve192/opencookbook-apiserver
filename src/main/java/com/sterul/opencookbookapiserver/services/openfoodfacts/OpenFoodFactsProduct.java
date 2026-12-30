package com.sterul.opencookbookapiserver.services.openfoodfacts;

import java.util.Arrays;
import java.util.Locale;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;
import com.sterul.opencookbookapiserver.entities.diary.UsedOpenFoodFactsProduct;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/**
 * A product as Open Food Facts describes it.
 *
 * @param brand       every one somebody named, separated by commas; null where nobody said, like the package size
 * @param portion     what it calls a serving, or one piece of that
 * @param unit        what the values are for 100 of, and what the sizes are in
 */
public record OpenFoodFactsProduct(String barcode, String name, String brand, DiaryUnit unit, Float packageSize,
        PortionSize portion, NutrientValues nutrients) {

    /** The first one; the others are often companies. Null where the name has any of them already. */
    public String shownBrand() {
        if (brand == null) {
            return null;
        }
        var brands = Arrays.stream(brand.split(",")).map(String::trim).filter(each -> !each.isEmpty()).toList();
        var plainName = name.toLowerCase(Locale.ROOT);
        return brands.isEmpty() || brands.stream().anyMatch(each -> plainName.contains(each.toLowerCase(Locale.ROOT)))
                ? null
                : brands.getFirst();
    }

    public UsedOpenFoodFactsProduct asUsed() {
        var shown = shownBrand();
        return new UsedOpenFoodFactsProduct(barcode, shown == null ? name : shown + " " + name, unit, packageSize, portion, nutrients);
    }
}
