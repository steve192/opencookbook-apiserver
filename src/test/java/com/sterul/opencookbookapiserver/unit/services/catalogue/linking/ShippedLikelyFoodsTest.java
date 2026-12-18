package com.sterul.opencookbookapiserver.unit.services.catalogue.linking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.RuleBook;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/** The foods the shipped catalogue most likely means by the known names inside typed names. */
class ShippedLikelyFoodsTest {

    private static final LinkSuggester SUGGESTER = new LinkSuggester(ShippedCatalogueMatcher.MATCHER);
    private static final RuleBook NO_RULES = new RuleBook(List.of());
    private static final Map<String, Aisle> AISLES = ShippedCatalogueDataset.READER.catalogue().foods().stream()
            .collect(Collectors.toMap(CatalogueDataset.Food::key, CatalogueDataset.Food::aisle));

    @ParameterizedTest
    @CsvSource({
            "Minutensteak, de, bls-U131100",
            "Rinderminutensteak, de, bls-U131100",
            "minute steak, en, bls-U131100",
            "Kartoffelbrei, de, bls-K110100",
            "Schokocreme, de, bls-S141000",
            "Zuckerwatte, de, bls-S111000",
    })
    void theLinkedFoodIsTheOnlyOne(String typed, String language, String food) {
        assertEquals(List.of(food), likelyFoods(typed, language).stream().map(MatchCandidate::foodKey).toList());
    }

    @Test
    void equallyLikelyMeatsShareTheirAisle() {
        var foods = likelyFoods("Hüftsteak", "de");

        assertTrue(foods.size() > 1);
        assertEquals(Set.of(Aisle.MEAT_FISH), aisles(foods));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Schokoladenhase", "Putenminutensteak"})
    void equallyLikelyFoodsMayDisagreeOnTheAisle(String typed) {
        assertNotEquals(1, aisles(likelyFoods(typed, "de")).size());
    }

    @Test
    void aTieThatMayGoOnGivesNoFood() {
        assertEquals(List.of(), likelyFoods("Lammhüftsteak", "de"));
    }

    private static List<MatchCandidate> likelyFoods(String typed, String language) {
        var inner = ShippedCatalogueMatcher.MATCHER.innerNames(typed, ShippedCatalogueDataset.NON_FOOD::isName);
        assertTrue(inner.changed());
        assertFalse(inner.parts().isEmpty());
        return SUGGESTER.likelyFoods(inner.name(), language, NO_RULES);
    }

    private static Set<Aisle> aisles(List<MatchCandidate> foods) {
        return foods.stream().map(food -> AISLES.get(food.foodKey())).collect(Collectors.toSet());
    }
}
