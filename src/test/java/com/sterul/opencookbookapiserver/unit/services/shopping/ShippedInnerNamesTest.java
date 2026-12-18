package com.sterul.opencookbookapiserver.unit.services.shopping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;
import com.sterul.opencookbookapiserver.services.catalogue.NonFoodItems;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.RuleBook;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;
import com.sterul.opencookbookapiserver.services.shopping.placement.InnerNames;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/** The known names inside typed names that neither the non-food list nor the matcher place, with the shipped catalogue. */
class ShippedInnerNamesTest {

    private static final NonFoodItems NON_FOOD = new NonFoodItems(ShippedCatalogueDataset.READER);
    private static final LinkSuggester SUGGESTER = new LinkSuggester(ShippedCatalogueMatcher.MATCHER);
    private static final RuleBook NO_RULES = new RuleBook(List.of());
    private static final Map<String, Aisle> AISLES = ShippedCatalogueDataset.READER.catalogue().foods().stream()
            .collect(Collectors.toMap(CatalogueDataset.Food::key, CatalogueDataset.Food::aisle));

    @ParameterizedTest
    @CsvSource({
            "Trockenshampoo, de, shampoo",
            "Babyshampoo, de, shampoo",
            "Erdbeershampoo, de, shampoo",
            "dry shampoo, en, shampoo",
            "Hasenfutter, de, pet-food",
    })
    void aNonFoodNameInsideIsFound(String typed, String language, String item) {
        assertEquals(Optional.empty(), linked(typed, language));
        assertEquals(item, nonFoodInside(typed, language).orElseThrow().key());
    }

    @ParameterizedTest
    @CsvSource({
            "Minutensteak, de, bls-U131100",
            "Rinderminutensteak, de, bls-U131100",
            "minute steak, en, bls-U131100",
            "Kartoffelbrei, de, bls-K110100",
            "Schokocreme, de, bls-S141000",
            "Zuckerwatte, de, bls-S111000",
    })
    void theNamesLeftFindTheFood(String typed, String language, String food) {
        assertEquals(Optional.empty(), linked(typed, language));
        var inner = inner(typed);

        assertTrue(inner.changed());
        assertTrue(nonFoodInside(typed, language).isEmpty());
        assertEquals(food, linked(inner.name(), language).orElseThrow().foodKey());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hüftsteak", "Lammhüftsteak"})
    void equallyLikelyMeatsShareTheirAisle(String typed) {
        assertEquals(Optional.empty(), linked(inner(typed).name(), "de"));
        assertEquals(Set.of(Aisle.MEAT_FISH), tiedAisles(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Schokoladenhase", "Putenminutensteak", "Zauberpulver"})
    void namesOfUnrelatedFoodsOrOfNothingKnownStayUnplaced(String typed) {
        var inner = inner(typed);

        assertTrue(nonFoodInside(typed, "de").isEmpty());
        assertFalse(inner.changed() && !inner.parts().isEmpty() && linked(inner.name(), "de").isPresent());
        assertTrue(tiedAisles(typed).size() != 1);
    }

    private static InnerNames inner(String typed) {
        return InnerNames.of(typed, word -> NON_FOOD.find(word, null).isPresent() || ShippedCatalogueMatcher.MATCHER.knowsWord(word));
    }

    private static Set<Aisle> tiedAisles(String typed) {
        return SUGGESTER.tiedBest(inner(typed).name(), "de", NO_RULES).stream()
                .map(candidate -> AISLES.get(candidate.foodKey()))
                .collect(Collectors.toSet());
    }

    private static Optional<CatalogueDataset.NonFoodItem> nonFoodInside(String typed, String language) {
        return inner(typed).parts().stream().flatMap(part -> NON_FOOD.find(part, language).stream()).findFirst();
    }

    private static Optional<MatchCandidate> linked(String name, String language) {
        return ShippedCatalogueMatcher.MATCHER.match(name, language);
    }
}
