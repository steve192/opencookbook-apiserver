package com.sterul.opencookbookapiserver.unit.services.catalogue.matching;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sterul.opencookbookapiserver.services.catalogue.matching.ProductNames;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;

class ProductNamesTest {

    private static final ProductNames NAMES = new ProductNames(ShippedCatalogueDataset.READER);

    @ParameterizedTest
    @CsvSource({
            "Vollmilch, Frische Vollmilch 3.5 % 1 l",
            "Crunchy muesli with nuts, Crunchy Muesli",
            "Haferflocken zart, Zarte Haferflocken 500 g",
            "Naturjoghurt, Naturjogurt",
            "Lait entier, Lait demi-écrémé entier"})
    void oneMaySayMoreThanTheOther(String one, String other) {
        assertTrue(NAMES.alike(one, other));
        assertTrue(NAMES.alike(other, one));
    }

    @ParameterizedTest
    @CsvSource({"Muesli, Dog biscuits", "Tomatensauce, Vollmilch", "500 g, 500 ml"})
    void differentWordsAreAnotherProduct(String one, String other) {
        assertFalse(NAMES.alike(one, other));
    }
}
