package com.sterul.opencookbookapiserver.unit.services.languages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;
import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchableFood;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatcherWeights;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader;
import com.sterul.opencookbookapiserver.services.ingredients.LineWords;
import com.sterul.opencookbookapiserver.services.ingredients.StatedSizes;
import com.sterul.opencookbookapiserver.services.recipeimport.text.RecipeTextReader;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;

/**
 * A language that exists only in test data, the catalogue's own plus languages/xx on the test classpath, is read
 * like the shipped ones: adding a language takes data, not code.
 */
class MadeUpLanguageTest {

    private static final String LANGUAGE = "xx";
    private static final String BUTTER = "bls-Q630000";
    private static final String SUGAR = "bls-S111000";
    private static final String SALT = "bls-R111000";
    /** "salt" means sugar in it, a false friend of English. */
    private static final Map<String, List<String>> NAMES = Map.of(BUTTER, List.of("bura"), SUGAR, List.of("salt"));

    private static final CatalogueDatasetReader READER = new CatalogueDatasetReader() {
        @Override
        public CatalogueDataset.Manifest manifest() {
            var shipped = ShippedCatalogueDataset.READER.manifest();
            return new CatalogueDataset.Manifest(shipped.label(), shipped.checksum(), shipped.files(),
                    Stream.concat(shipped.languages().stream(), Stream.of(LANGUAGE)).toList(), shipped.foods(),
                    shipped.attributions(), shipped.sources());
        }

        @Override
        public CatalogueDataset.Lexicons lexicons() {
            var lexicons = new ArrayList<>(ShippedCatalogueDataset.READER.lexicons().lexicons());
            lexicons.add(new CatalogueDataset.Lexicon(LANGUAGE, Map.of("tablespoon", List.of("kupi")), null, null, null,
                    List.of("ze"), Map.of("oni", 1.0, "dua", 2.0), List.of("tu"), List.of("ata"), List.of("plas"),
                    List.of("eka"), null));
            return new CatalogueDataset.Lexicons(lexicons);
        }
    };

    private static final CatalogueMatcher MATCHER = matcher();
    private static final UnitLexicon UNIT_LEXICON = new UnitLexicon(READER);
    private static final LineWords LINE_WORDS = new LineWords(READER);
    private static final StatedSizes STATED_SIZES = new StatedSizes(UNIT_LEXICON, LINE_WORDS);
    private static final IngredientLineReader LINE_READER = new IngredientLineReader(
            UNIT_LEXICON, LINE_WORDS, MATCHER, STATED_SIZES);

    @Test
    void itsWordsAreStemmedElidedAndStoppedAsItsSettingsSay() {
        assertEquals(Optional.of(BUTTER), linked("l'burai", LANGUAGE));
        assertEquals(Optional.of(BUTTER), linked("ka bura", LANGUAGE));
    }

    @Test
    void aWordOfTwoLanguagesMeansWhatTheAccountsLanguageSaysItMeans() {
        assertEquals(SUGAR, MATCHER.rank("salt", LANGUAGE, 1).getFirst().foodKey());
        assertEquals(SALT, MATCHER.rank("salt", "en", 1).getFirst().foodKey());
    }

    @Test
    void anIngredientLineUsesItsUnitWords() {
        var line = LINE_READER.read("2 kupi l'burai", LANGUAGE).orElseThrow();

        assertEquals(2f, line.amount());
        assertEquals("kupi", line.unit());
        assertEquals("l'burai", line.name());
    }

    @Test
    void anIngredientLineUsesItsNumberRangeAndConnectorWords() {
        var line = LINE_READER.read("oni tu dua kupi ze bura", LANGUAGE).orElseThrow();

        assertEquals(1f, line.amount());
        assertEquals("kupi", line.unit());
        assertEquals("bura", line.name());
    }

    @Test
    void anIngredientLineUsesItsAdditionAndAlternativeWords() {
        assertEquals(3f, LINE_READER.read("oni kupi plas dua kupi bura", LANGUAGE).orElseThrow().amount());
        assertEquals("ata dua kupi salt", LINE_READER.read("oni kupi bura ata dua kupi salt", LANGUAGE).orElseThrow().note());
    }

    @Test
    void aStatedSizeIsPerPieceWhereItsWordsSaySo() {
        assertTrue(STATED_SIZES.in("eka 150 g").orElseThrow().perPiece());
        assertFalse(STATED_SIZES.in("150 g").orElseThrow().perPiece());
    }

    @Test
    void aRecipeTextUsesItsHeadings() {
        var recipe = new RecipeTextReader(UNIT_LEXICON).read("Bura kuki\n\nIngrediki:\n2 kupi l'burai\n1 kupi salt\n\nPreparati:\nMiksi ali.");

        assertEquals(List.of("2 kupi l'burai", "1 kupi salt"), recipe.ingredientLines());
        assertEquals(List.of("Miksi ali."), recipe.steps());
    }

    private static Optional<String> linked(String name, String language) {
        return MATCHER.match(name, language).map(MatchCandidate::foodKey);
    }

    private static CatalogueMatcher matcher() {
        var matcher = new CatalogueMatcher(READER, MatcherWeights.shipped(READER));
        matcher.rebuild(READER.catalogue().foods().stream()
                .map(food -> new MatchableFood(food.key(), food.variantOf(), Set.copyOf(food.states()), Stream.concat(
                        food.names().stream().map(name -> new MatchableFood.Name(name.language(), name.name())),
                        NAMES.getOrDefault(food.key(), List.of()).stream().map(name -> new MatchableFood.Name(LANGUAGE, name)))
                        .toList()))
                .toList());
        return matcher;
    }
}
