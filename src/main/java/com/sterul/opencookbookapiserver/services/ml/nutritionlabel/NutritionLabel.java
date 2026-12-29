package com.sterul.opencookbookapiserver.services.ml.nutritionlabel;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

/**
 * What was read off a nutrition table.
 *
 * @param nutrients per 100 of the unit; null where a value could not be read for sure
 * @param unit      null when the label does not say what its 100 are
 */
public record NutritionLabel(NutrientValues nutrients, DiaryUnit unit) {
}
