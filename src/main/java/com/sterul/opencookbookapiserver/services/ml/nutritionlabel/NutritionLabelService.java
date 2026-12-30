package com.sterul.opencookbookapiserver.services.ml.nutritionlabel;

import java.util.Map;

import org.springframework.stereotype.Service;

import com.google.gson.annotations.SerializedName;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.services.ml.MlResults;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;

/** Puts what the subsystem read off a package into the terms of the food diary. */
@Service
@ConditionalOnMlConfigured
public class NutritionLabelService {

    private static final Map<String, DiaryUnit> UNITS = Map.of("g", DiaryUnit.GRAM, "ml", DiaryUnit.MILLILITRE);

    /** @throws MlSubsystemException when the result cannot be read */
    public NutritionLabel read(String resultJson) {
        var result = parse(resultJson);
        var values = result.values();
        var nutrients = NutrientValues.builder()
                .energyKcal(values.energyKcal())
                .fat(values.fat())
                .saturatedFat(values.saturatedFat())
                .carbohydrates(values.carbohydrates())
                .sugar(values.sugar())
                .fibre(values.fibre())
                .protein(values.protein())
                .salt(values.salt())
                .build();
        return new NutritionLabel(nutrients, result.unit() == null ? null : UNITS.get(result.unit()));
    }

    private static Result parse(String resultJson) {
        return MlResults.read(resultJson, Result.class)
                .filter(result -> result.values() != null)
                .orElseThrow(MlResults::incomplete);
    }

    private record Result(Values values, String unit) {
    }

    private record Values(
            @SerializedName("energy_kcal") Float energyKcal,
            Float fat,
            @SerializedName("saturated_fat") Float saturatedFat,
            Float carbohydrates,
            Float sugar,
            Float fibre,
            Float protein,
            Float salt) {
    }
}
