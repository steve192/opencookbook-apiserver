package com.sterul.opencookbookapiserver.controllers.ml.responses;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.services.ml.nutritionlabel.NutritionLabel;

/**
 * @param nutrients per 100 of the unit; null where a value could not be read for sure
 * @param unit      null when the label does not say what its 100 are
 */
public record NutritionLabelResponse(Nutrients nutrients, DiaryUnit unit) {

    public static NutritionLabelResponse of(NutritionLabel label) {
        return new NutritionLabelResponse(Nutrients.of(label.nutrients()), label.unit());
    }
}
