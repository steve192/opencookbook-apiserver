package com.sterul.opencookbookapiserver.unit.services.openfoodfacts;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsProduct;

class OpenFoodFactsProductTest {

    @ParameterizedTest
    @CsvSource(textBlock = """
            Example Mill,                       Müsli,              Example Mill, Example Mill Müsli
            'Example Mill, EXAMPLE FOODS GMBH', Müsli,              Example Mill, Example Mill Müsli
            'Example Mill, Other',              EXAMPLE MILL Müsli, ,             EXAMPLE MILL Müsli
            ,                                   Müsli,              ,             Müsli
            'Company, Example Mill',            Example Mill Müsli, ,             Example Mill Müsli
            ', Example Mill',                   Müsli,              Example Mill, Example Mill Müsli
            ',',                                Müsli,              ,             Müsli
            """)
    void isNamedWithTheBrandOnItsPackageOnce(String brand, String name, String shownBrand, String fullName) {
        var product = new OpenFoodFactsProduct("4006381333931", name, brand, DiaryUnit.GRAM, null, null, new NutrientValues());

        assertThat(product.shownBrand()).isEqualTo(shownBrand);
        assertThat(product.asUsed().fullName()).isEqualTo(fullName);
    }
}
