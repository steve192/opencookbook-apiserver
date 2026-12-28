package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;
import java.util.function.Function;

import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/**
 * The nutrients of several entries, each summed over the entries that know it.
 *
 * @param sums         null where no entry knows the nutrient
 * @param knownForKcal per nutrient the energy of the entries that know it, to say how much of the food a sum covers
 */
public record NutrientTotals(NutrientValues sums, NutrientValues knownForKcal) {

    static NutrientTotals of(List<DiaryEntry> entries) {
        var nutrients = entries.stream().map(DiaryEntry::getNutrients).toList();
        return new NutrientTotals(
                each(getter -> sum(nutrients, getter, getter)),
                each(getter -> sum(nutrients, getter, NutrientValues::getEnergyKcal)));
    }

    private static NutrientValues each(Function<Function<NutrientValues, Float>, Float> value) {
        return new NutrientValues(value.apply(NutrientValues::getEnergyKcal), value.apply(NutrientValues::getEnergyKj),
                value.apply(NutrientValues::getFat), value.apply(NutrientValues::getSaturatedFat),
                value.apply(NutrientValues::getCarbohydrates), value.apply(NutrientValues::getSugar),
                value.apply(NutrientValues::getFibre), value.apply(NutrientValues::getProtein),
                value.apply(NutrientValues::getSalt));
    }

    private static Float sum(List<NutrientValues> nutrients, Function<NutrientValues, Float> known,
            Function<NutrientValues, Float> summed) {
        var values = nutrients.stream().filter(one -> known.apply(one) != null).map(summed).toList();
        return values.isEmpty() ? null : (float) values.stream().mapToDouble(Float::doubleValue).sum();
    }
}
