package com.sterul.opencookbookapiserver.unit.services.catalogue.matching;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.matching.InnerNames;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;

/** The non-food names the shipped catalogue finds inside typed names. */
class ShippedInnerNamesTest {

    @ParameterizedTest
    @CsvSource({
            "Trockenshampoo, shampoo",
            "Babyshampoo, shampoo",
            "Erdbeershampoo, shampoo",
            "dry shampoo, shampoo",
            "Hasenfutter, pet-food",
    })
    void aNonFoodNameInsideIsFound(String typed, String item) {
        assertEquals(Set.of(item), nonFoodInside(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Schokocreme", "Zuckerwatte", "Kaffeepads", "Kaffeetabs", "Schwammerl", "Bouquet garni"})
    void foodsHoldNoNonFoodName(String typed) {
        assertEquals(Set.of(), nonFoodInside(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Minutensteak", "Kartoffelbrei", "Zauberpulver"})
    void namesWithAnUnknownPartAreChanged(String typed) {
        assertTrue(innerNames(typed).changed());
    }

    private static Set<String> nonFoodInside(String typed) {
        return innerNames(typed).parts().stream()
                .flatMap(part -> ShippedCatalogueDataset.NON_FOOD.find(part, null).stream())
                .map(CatalogueDataset.NonFoodItem::key)
                .collect(Collectors.toSet());
    }

    private static InnerNames innerNames(String typed) {
        return ShippedCatalogueMatcher.MATCHER.innerNames(typed, ShippedCatalogueDataset.NON_FOOD::isName);
    }
}
