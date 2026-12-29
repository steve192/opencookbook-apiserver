package com.sterul.opencookbookapiserver.unit.services.diary;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.controllers.diary.requests.DiaryProductRequest;
import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;

import jakarta.validation.Validation;
import jakarta.validation.Validator;

/** What can be on a nutrition label, checked before it is stored. */
class DiaryProductLabelTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void aLitreOfSyrupHoldsMoreThanAHundredGramsPer100Ml() {
        assertTrue(isValid(DiaryUnit.MILLILITRE, label(400, 0, 0, 104, 104)));
        assertFalse(isValid(DiaryUnit.GRAM, label(400, 0, 0, 104, 104)));
    }

    @Test
    void partsAreNoMoreThanWhatTheyArePartOf() {
        assertTrue(isValid(DiaryUnit.GRAM, label(400, 10, 10, 50, 50)));
        assertFalse(isValid(DiaryUnit.GRAM, label(400, 10, 10.1f, 50, 50)));
        assertFalse(isValid(DiaryUnit.GRAM, label(400, 10, 10, 50, 50.1f)));
        assertFalse(isValid(DiaryUnit.GRAM, label(901, 10, 10, 50, 50)));
    }

    @Test
    void valuesAreForWeightOrVolume_andEitherLinkedOrTyped() {
        assertFalse(isValid(DiaryUnit.SERVING, label(400, 10, 10, 50, 50)));
        assertTrue(VALIDATOR.validate(new DiaryProductRequest(null, "Milk", null, DiaryUnit.GRAM, 1L, null)).isEmpty());
        assertFalse(VALIDATOR.validate(new DiaryProductRequest(null, "Milk", null, DiaryUnit.GRAM, 1L, label(400, 10, 10, 50, 50))).isEmpty());
        assertFalse(VALIDATOR.validate(new DiaryProductRequest(null, "Milk", null, DiaryUnit.GRAM, null, null)).isEmpty());
    }

    private static boolean isValid(DiaryUnit unit, Nutrients label) {
        return VALIDATOR.validate(new DiaryProductRequest(null, "Something", null, unit, null, label)).isEmpty();
    }

    private static Nutrients label(float kcal, float fat, float saturatedFat, float carbohydrates, float sugar) {
        return new Nutrients(kcal, null, fat, saturatedFat, carbohydrates, sugar, null, 0f, 0f);
    }
}
