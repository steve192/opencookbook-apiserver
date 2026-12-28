package com.sterul.opencookbookapiserver.unit.services.shopping.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.RuleBook;
import com.sterul.opencookbookapiserver.services.shopping.history.ProductKeys;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/** Which shopping names count as one product with the shipped catalogue. */
class ProductKeysTest {

    private ProductKeys products;

    @BeforeEach
    void setup() {
        var rules = mock(NameRuleService.class);
        when(rules.ruleBookFor(anyString())).thenReturn(new RuleBook(List.of()));
        products = new ProductKeys(ShippedCatalogueDataset.NON_FOOD, new LinkSuggester(ShippedCatalogueMatcher.MATCHER), rules);
    }

    @ParameterizedTest
    @CsvSource({"knoblauch,knoblauchzehen", "zwiebel,zwiebel(n)", "möhren,karotte", "paprika,rote paprika",
            "knoblauch,garlic", "toilettenpapier,klopapier"})
    void otherNamesOfAProductCountAsIt(String name, String otherName) {
        assertEquals(products.of(name), products.of(otherName));
    }

    @ParameterizedTest
    @CsvSource({"milch,hafermilch", "milch,milka vollmilch", "sahne,bebanthen nasen creme", "lachs,räucherlachs",
            "tomaten,tomatenmark"})
    void whatMerelySoundsAlikeDoesNot(String name, String otherName) {
        assertNotEquals(products.of(name), products.of(otherName));
    }

    @Test
    void aNameTheCatalogueDoesNotKnowIsItsOwnProduct() {
        assertEquals("trockenshampoo", products.of("trockenshampoo"));
    }
}
