package com.sterul.opencookbookapiserver.unit.services.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;

class UnitLexiconTest {

    private final UnitLexicon lexicon = ShippedCatalogueDataset.UNIT_LEXICON;

    /** Every unit the app offered before units came from the dataset; recipes are written in them. */
    static Stream<String> unitsOfEarlierReleases() {
        return Stream.of(
            "Becher",
            "Beet/e",
            "Beutel",
            "Blatt",
            "Blätter",
            "Bund",
            "Bündel",
            "cl",
            "cm",
            "dicke",
            "dl",
            "Dose",
            "Dose/n",
            "dünne",
            "Ecke(n)",
            "Eimer",
            "einige",
            "einige Stiele",
            "EL",
            "EL gehäuft",
            "EL gestr.",
            "etwas",
            "evtl.",
            "extra",
            "Fässchen",
            "Fläschchen",
            "Flasche",
            "Flaschen",
            "g",
            "Glas",
            "Gläser",
            "gr. Dose/n",
            "gr. Flasche(n)",
            "gr. Glas",
            "gr. Gläser",
            "gr. Kopf",
            "gr. Scheibe(n)",
            "gr. Stück(e)",
            "große",
            "großen",
            "großer",
            "großes",
            "halbe",
            "Halm(e)",
            "Handvoll",
            "Kästchen",
            "kg",
            "kl. Bund",
            "kl. Dose/n",
            "kl. Flasche/n",
            "kl. Glas",
            "kl. Gläser",
            "kl. Kopf",
            "kl. Scheibe(n)",
            "kl. Stange(n)",
            "kl. Stück(e)",
            "kleine",
            "kleiner",
            "kleines",
            "Knolle/n",
            "Kopf",
            "Köpfe",
            "Körner",
            "Kugel",
            "Kugel/n",
            "Kugeln",
            "Liter",
            "m.-große",
            "m.-großer",
            "m.-großes",
            "mehr",
            "mg",
            "ml",
            "Msp.",
            "n. B.",
            "Paar",
            "Paket",
            "Pck.",
            "Pkt.",
            "Platte/n",
            "Port.",
            "Prise(n)",
            "Prisen",
            "Prozent %",
            "Riegel",
            "Ring/e",
            "Rippe/n",
            "Rispe(n)",
            "Rolle(n)",
            "Schälchen",
            "Scheibe/n",
            "Schuss",
            "Spritzer",
            "Stange/n",
            "Stängel",
            "Staude(n)",
            "Stick(s)",
            "Stiel/e",
            "Stiele",
            "Streifen",
            "Stück(e)",
            "Tablette(n)",
            "Tafel",
            "Tafeln",
            "Tasse",
            "Tasse/n",
            "Teil/e",
            "TL",
            "TL gehäuft",
            "TL gestr.",
            "Topf",
            "Tropfen",
            "Tube/n",
            "Tüte/n",
            "viel",
            "wenig",
            "Würfel",
            "Wurzel",
            "Wurzel/n",
            "Zehe/n",
            "Zweig/e");
    }

    @ParameterizedTest
    @MethodSource("unitsOfEarlierReleases")
    void aUnitOfAnEarlierReleaseIsStillKnown(String unit) {
        assertTrue(lexicon.isKnownUnit(unit), unit);
    }

    @Test
    void theWordsOfEveryLanguageStandForTheSameUnit() {
        assertEquals("tablespoon", key("EL"));
        assertEquals("tablespoon", key("Esslöffel"));
        assertEquals("tablespoon", key("tbsp"));
    }

    @Test
    void capitalisationAndSpacingDoNotMatter() {
        assertEquals("teaspoon", key("  tl  "));
        assertEquals(key("TL gehäuft"), key("tl   gehäuft"));
    }

    @Test
    void anUnknownWordIsNoUnit() {
        assertFalse(lexicon.isKnownUnit("Schnapsglas"));
        assertFalse(lexicon.isKnownUnit(null));
    }

    @Test
    void aUnitIsWrittenAsItsLanguageWritesIt() {
        assertEquals("c. à soupe", lexicon.inLanguage("EL", "fr"));
        assertEquals("EL", lexicon.inLanguage("tbsp", "de"));
        assertEquals("Schnapsglas", lexicon.inLanguage("Schnapsglas", "fr"));
        assertEquals("EL", lexicon.inLanguage("EL", "xx"));
        assertEquals("EL", lexicon.inLanguage("EL", null));
    }

    @Test
    void theCommonUnitsAreOfferedFirst_theOthersByName() {
        var words = lexicon.wordsIn("de");
        assertEquals(List.of("g", "kg", "ml", "l", "EL", "TL", "Stück", "Prise"), words.subList(0, 8));
        var others = words.subList(12, words.size());
        assertEquals(others.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList(), others);
        assertEquals(words.size(), Set.copyOf(words).size());
        assertEquals("cup", lexicon.wordsIn("en").getFirst());
        assertEquals(List.of(), lexicon.wordsIn("xx"));
    }

    @Test
    void aUnitIsFoundByItsKey() {
        assertEquals(CatalogueDataset.UnitKind.MASS, lexicon.unit("gram").orElseThrow().kind());
    }

    private String key(String word) {
        return lexicon.resolve(word).orElseThrow().key();
    }
}
