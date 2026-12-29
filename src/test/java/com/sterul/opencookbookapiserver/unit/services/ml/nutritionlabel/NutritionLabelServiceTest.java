package com.sterul.opencookbookapiserver.unit.services.ml.nutritionlabel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.nutritionlabel.NutritionLabelService;

class NutritionLabelServiceTest {

    private final NutritionLabelService cut = new NutritionLabelService();

    @Test
    void everyValueReachesItsNutrient() {
        var label = cut.read("""
                {"values": {"energy_kcal": 1, "fat": 2, "saturated_fat": 3, "carbohydrates": 4, "sugar": 5,
                 "fibre": 6, "protein": 7, "salt": 8}, "unit": "ml"}""");

        var nutrients = label.nutrients();
        assertEquals(1, nutrients.getEnergyKcal());
        assertEquals(2, nutrients.getFat());
        assertEquals(3, nutrients.getSaturatedFat());
        assertEquals(4, nutrients.getCarbohydrates());
        assertEquals(5, nutrients.getSugar());
        assertEquals(6, nutrients.getFibre());
        assertEquals(7, nutrients.getProtein());
        assertEquals(8, nutrients.getSalt());
        assertEquals(DiaryUnit.MILLILITRE, label.unit());
    }

    @Test
    void whatCouldNotBeReadIsMissing() {
        var label = cut.read("{\"values\": {\"fat\": 2}, \"unit\": null}");

        assertNull(label.nutrients().getSalt());
        assertNull(label.unit());
    }

    @Test
    void aPhotographWithoutATableHasNoValues() {
        assertNull(cut.read("{\"values\": {}, \"unit\": null}").nutrients().getEnergyKcal());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "not json", "{\"values\": 3}"})
    void aResultOfAnotherShapeIsAFailedScan(String result) {
        assertThrows(MlSubsystemException.class, () -> cut.read(result));
    }
}
