package com.sterul.opencookbookapiserver.unit.services.ingredients;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader.IngredientLine;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;

class IngredientLineReaderTest {

    private final IngredientLineReader cut = ShippedCatalogueDataset.ingredientLineReader();

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "1EL Butter                           | 1    | EL             | Butter",
        "1 1/2EL Butter                       | 1.5  | EL             | Butter",
        "1 1/2 Butter                         | 1.5  | ''             | Butter",
        "1½ EL  Butter                        | 1.5  | EL             | Butter",
        "½ EL Butter                          | 0.5  | EL             | Butter",
        "1.5 Butter                           | 1.5  | ''             | Butter",
        "Butter                               | -    | ''             | Butter",
        "1 Pck. Vanillezucker                 | 1    | Pck.           | Vanillezucker",
        "1 wobbelybit Butter                  | 1    | ''             | wobbelybit Butter",
        "200g Schmelzkäse                     | 200  | g              | Schmelzkäse",
        "100g geriebener Käse zum Überbacken  | 100  | g              | geriebener Käse zum Überbacken",
        "1,5 l Wasser                         | 1.5  | l              | Wasser",
        "1/2 TL Salz                          | 0.5  | TL             | Salz",
        "½ Zitrone                            | 0.5  | ''             | Zitrone",
        "- 2 Eier                             | 2    | ''             | Eier",
        "2-3 Zehen Knoblauch                  | 2    | Zehen          | Knoblauch",
        "200 - 300 ml Brühe                   | 200  | ml             | Brühe",
        "1x Lauch                             | 1    | ''             | Lauch",
        "1x Prise Muskatnuss                  | 1    | Prise          | Muskatnuss",
        "nach Geschmack Pfeffer*              | -    | nach Geschmack | Pfeffer*",
        "Prise Zimt                           | -    | Prise          | Zimt",
        "EL, Olivenöl                         | -    | EL             | Olivenöl",
        "kl. Dose/n Mais                      | -    | kl. Dose/n     | Mais",
    })
    void amountUnitAndNameAreReadOff(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), read(written));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "200 g de farine                   | 200 | g            | farine",
        "1 c. à soupe d'huile d'olive      | 1   | c. à soupe   | huile d'olive",
        "2 gousses d’ail                   | 2   | gousses      | ail",
        "une pincée de sel                 | 1   | pincée       | sel",
        "Deux oignons                      | 2   | ''           | oignons",
        "2 à 3 c. à café de cumin          | 2   | c. à café    | cumin",
        "3 ou 4 tomates                    | 3   | ''           | tomates",
        "un peu de beurre                  | -   | un peu       | beurre",
        "farine : 200 g                    | 200 | g            | farine",
        "huile d'olive                     | -   | ''           | huile d'olive",
        "1 tranche de pain de mie          | 1   | tranche      | pain de mie",
        "1 c. à thé de sel                 | 1   | c. à thé     | sel",
        "1 c. à soupe rase de sucre        | 1   | c. à soupe rase | sucre",
    })
    void frenchLinesAreReadWithTheirNumberRangeAndConnectorWords(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), cut.read(written, "fr").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "a pinch of salt                   | 1    | pinch   | salt",
        "two onions                        | 2    | ''      | onions",
        "2 to 3 garlic cloves              | 2    | ''      | garlic cloves",
        "1-1/4 cups grated cheese          | 1.25 | cups    | grated cheese",
        "1-2 cups milk                     | 1    | cups    | milk",
    })
    void numberWordsAndUsMixedNumbersAreRead(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), cut.read(written, "en").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "2 (15 oz) cans chickpeas                     | 2   | cans  | chickpeas        | 15 oz",
        "1 can (14 oz) coconut milk                   | 1   | can   | coconut milk     | 14 oz",
        "2 cans (14-1/2 ounces each) tomatoes         | 2   | cans  | tomatoes         | 14-1/2 ounces each",
        "3 x 400g cans tomatoes                       | 3   | cans  | tomatoes         | 400g",
        "1 (8-oz.) jar olives                         | 1   | jar   | olives           | 8-oz.",
        "2 Lachsfilets (à 150 g)                      | 2   | ''    | Lachsfilets      | à 150 g",
        "225g/ 7.9oz halloumi                         | 225 | g     | halloumi         | 7.9oz",
        "50g / 3 1/2 tbsp butter                      | 50  | g     | butter           | 3 1/2 tbsp",
        "500 g/1 lb chicken thighs                    | 500 | g     | chicken thighs   | 1 lb",
        "50 g / 3 c. à soupe de beurre                | 50  | g     | beurre           | 3 c. à soupe",
    })
    void aSizeOrTheSameAmountInOtherUnitsGoesToTheNote(String written, Float amount, String unit, String name, String note) {
        assertEquals(new IngredientLine(amount, unit, name, note), cut.read(written, "en").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1.000 g Mehl          | 1000  | g  | Mehl",
        "1,500 g flour         | 1500  | g  | flour",
        "2.500 ml Brühe        | 2500  | ml | Brühe",
        "Mehl 1.000 g          | 1000  | g  | Mehl",
        "1.250 kg Kartoffeln   | 1.25  | kg | Kartoffeln",
        "0.125 l Weißwein      | 0.125 | l  | Weißwein",
        "1.5 g Salz            | 1.5   | g  | Salz",
    })
    void aSeparatorBeforeThreeDigitsMeansThousandsOnlyInSmallUnits(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), cut.read(written, "de").orElseThrow());
    }

    @Test
    void aSlashWithoutAnAmountAfterItIsPartOfTheName() {
        assertEquals(new IngredientLine(1f, "", "Bund/Topf Basilikum", ""), cut.read("1 Bund/Topf Basilikum", "de").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"200 g (7 oz)", "50 g / 3 tbsp", "1/2 cup plus 2 tbsp"})
    void anAmountWithOnlyItsSizeOrAnAdditionNamesNoIngredient(String written) {
        assertTrue(cut.read(written, "en").isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1/4 c. plus 1/2 c. whole milk                    | 0.75      | c.    | whole milk          | ''",
        "1/4 c. (30 g.) plus 3 c. (360 g.) bread flour    | 3.25      | c.    | bread flour         | ''",
        "1/2 cup plus 2 tablespoons cheese, divided       | 0.5       | cup   | cheese              | 'divided, plus 2 tablespoons'",
        "175g icing sugar plus extra to serve             | 175       | g     | icing sugar         | plus extra to serve",
        "2 pincées de poivre + 5 baies                    | 2         | pincées | poivre            | + 5 baies",
        "1 cup monterey jack cheese or 1 cup cheddar      | 1         | cup   | monterey jack cheese | or 1 cup cheddar",
        "200 g Butter oder 150 ml Öl                      | 200       | g     | Butter              | oder 150 ml Öl",
        "½ Flasche Rumaroma oder 2 EL Rum                 | 0.5       | Flasche | Rumaroma          | oder 2 EL Rum",
        "2 c. frozen or fresh cranberries                 | 2         | c.    | frozen or fresh cranberries | ''",
        "1 EL Erdnuss- oder Rapsöl                        | 1         | EL    | Erdnuss- oder Rapsöl | ''",
    })
    void anAdditionInTheSameUnitAddsUpAndAnyOtherOrAnAlternativeGoesToTheNote(String written, Float amount, String unit,
            String name, String note) {
        assertEquals(new IngredientLine(amount, unit, name, note), cut.read(written, "en").orElseThrow());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "2 à 3 oignons          | fr | 2 | oignons",
        "2 ou 3 tomates         | de | 2 | tomates",
        "2 to 3 onions          | de | 2 | onions",
        "2 à 150 g Lachsfilet   | de | 2 | à 150 g Lachsfilet",
        "2 à 150 g Lachsfilet   | -  | 2 | à 150 g Lachsfilet",
    })
    void aRangeWordOfAnyLanguageCountsUnlessTheLinesLanguageReadsItOtherwise(String written, String language, Float amount,
            String name) {
        assertEquals(new IngredientLine(amount, "", name, ""), cut.read(written, language).orElseThrow());
    }

    @Test
    void anAccentWrittenAsTwoCharactersIsReadAsOne() {
        assertEquals(new IngredientLine(1F, "c. à soupe", "huile", ""), cut.read("1 c. a\u0300 soupe d'huile", "fr").orElseThrow());
    }

    @Test
    void aSourceGivingTheAmountApartLosesTheConnectorToo() {
        assertEquals(new IngredientLine(200F, "g", "farine", ""), cut.read(200F, "g", "de farine", "", "fr").orElseThrow());
        assertEquals(new IngredientLine(null, "", "de Cecco", ""), cut.read(null, "", "de Cecco", "", "fr").orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Schmelzkäse", "4er Pack Eier", "7-Up", "8-Kräuter-Mischung", "Prise", "Zwiebel(n)"})
    void aNameWithoutAmountUnitOrNoteStaysAsWritten(String written) {
        assertEquals(new IngredientLine(null, "", written, ""), read(written));
    }

    @Test
    void aNonBreakingOrThinSpaceSeparatesLikeAnyOther() {
        assertEquals(new IngredientLine(80F, "g", "gehackte Mandeln", ""), read("80 g gehackte Mandeln"));
        assertEquals(new IngredientLine(200F, "g", "Joghurt", ""), read("200 g Joghurt"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Mehl (ca. 200 g)   | 200 | g  | Mehl",
        "Käse , ca. 100 g   | 100 | g  | Käse",
        "Mehl 200 g         | 200 | g  | Mehl",
        "Mehl: 1 EL         | 1   | EL | Mehl",
        "sucre : 2 c. à soupe | 2 | c. à soupe | sucre",
        "Butter - 60 g      | 60  | g  | Butter",
        "Sahne \u2013 200 ml | 200 | ml | Sahne",
        "Mehl \u2014 1 EL    | 1   | EL | Mehl",
        "Eier - 3           | 3   | '' | Eier",
    })
    void anAmountAtTheEndIsReadWithItsUnitOrAfterASeparator(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), read(written));
    }

    @Test
    void aBareNumberAfterTheNameIsPartOfIt() {
        assertEquals(new IngredientLine(null, "", "Weizenmehl 550", ""), read("Weizenmehl 550"));
        assertEquals(new IngredientLine(200F, "g", "Weizenmehl 550", ""), read("200g Weizenmehl 550"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "2 EL Butter, weich             | 2   | EL    | Butter       | weich",
        "1,5 EL Butter, weich           | 1.5 | EL    | Butter       | weich",
        "1 Zwiebel, fein gehackt        | 1   | ''    | Zwiebel      | fein gehackt",
        "1 Dose Kichererbsen, abgetropft | 1  | Dose  | Kichererbsen | abgetropft",
        "2 Stück Ingwer (frisch)        | 2   | Stück | Ingwer       | frisch",
        "Stück Ingwer (klein)           | -   | Stück | Ingwer       | klein",
        "100 g Gouda (48 % Fett)        | 100 | g     | Gouda        | 48 % Fett",
        "Kartoffeln (festkochend)       | -   | ''    | Kartoffeln   | festkochend",
        "Zwiebel(n), in Ringen          | -   | ''    | Zwiebel(n)   | in Ringen",
    })
    void whatDoesNotSingleOutAnotherFoodIsANote(String written, Float amount, String unit, String name, String note) {
        assertEquals(new IngredientLine(amount, unit, name, note), read(written));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "400 g Tomaten, passiert        | 400 | g  | Tomaten, passiert",
        "200 g Weizenmehl, Type 550     | 200 | g  | Weizenmehl, Type 550",
        "300 g Spinat (TK)              | 300 | g  | Spinat (TK)",
    })
    void whatSinglesOutAnotherFoodStaysInTheName(String written, Float amount, String unit, String name) {
        assertEquals(new IngredientLine(amount, unit, name, ""), read(written));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1/4 cup roughly chopped dill (or parsley)   | en | 0.25 | cup | roughly chopped dill | or parsley",
        "1/4 cup roughly chopped dill ((or parsley)) | en | 0.25 | cup | roughly chopped dill | (or parsley)",
        "1 Bund Dill (oder Petersilie)               | de | 1    | Bund | Dill                | oder Petersilie",
        "1 c. à soupe d'aneth (ou persil)            | fr | 1    | c. à soupe | aneth         | ou persil",
    })
    void anAlternativeInTheNoteNeverSinglesOutAFood(String written, String language, Float amount, String unit, String name,
            String note) {
        assertEquals(new IngredientLine(amount, unit, name, note), cut.read(written, language).orElseThrow());
    }

    @Test
    void eachPartOfANoteIsJudgedOnItsOwn() {
        assertEquals(new IngredientLine(400F, "g", "Tomaten, passiert", "groß"), read("400 g Tomaten, passiert, groß"));
        assertEquals(new IngredientLine(400F, "g", "Tomaten, passiert", "groß"), read("400 g Tomaten, groß, passiert"));
    }

    @Test
    void partsAfterTheFirstFewAreNoteWithoutAskingTheCatalogue() {
        assertEquals(new IngredientLine(400F, "g", "Tomaten", "groß, reif, frisch, passiert"),
                read("400 g Tomaten, groß, reif, frisch, passiert"));
    }

    @Test
    void englishLinesAreReadTheSameWay() {
        assertEquals(new IngredientLine(2F, "tbsp", "butter", "softened"), cut.read("2 tbsp butter, softened", "en").orElseThrow());
    }

    @Test
    void aSourceGivingTheNoteApartIsReadTheSameWay() {
        assertEquals(new IngredientLine(2F, "EL", "Butter", "weich"), cut.read(2F, "EL", "Butter", ", weich", "de").orElseThrow());
        assertEquals(new IngredientLine(200F, "g", "Mehl", "Type 405"), cut.read(200F, "g", "Mehl", "(Type 405)", "de").orElseThrow());
        assertEquals(new IngredientLine(400F, "g", "Tomaten, passiert", ""), cut.read(400F, "g", "Tomaten", "passiert", "de").orElseThrow());
        assertTrue(cut.read(1F, "", " ", "weich", "de").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"200 g", ""})
    void aLineThatNamesNothingIsNoIngredient(String written) {
        assertTrue(cut.read(written, "de").isEmpty(), written);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "200g Schmelzkäse         | 200 | g          | Schmelzkäse",
        "Prise Zimt               | -   | Prise      | Zimt",
        "kl. Dose/n Mais          | -   | kl. Dose/n | Mais",
        "Mehl (ca. 200 g)         | 200 | g          | Mehl",
        "Käse , ca. 100 g         | 100 | g          | Käse",
        "200 g Butter, weich      | 200 | g          | Butter, weich",
        "Stück Ingwer (klein)     | -   | Stück      | Ingwer (klein)",
    })
    void aNameGivesUpItsAmountAndUnitButKeepsItsNote(String name, Float amount, String unit, String rest) {
        assertEquals(new IngredientLine(amount, unit, rest, ""), cut.quantityOf(name, "de").orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Schmelzkäse", "Gouda (48 % Fett)", "Butter, weich", "4er Pack Eier", "7-Up", "Prise", "200 g"})
    void aNameWithoutAmountOrUnitOrWithNothingElseHasNoQuantity(String name) {
        assertTrue(cut.quantityOf(name, "de").isEmpty(), name);
    }

    @Test
    void aNameIsReadInItsOwnersLanguage() {
        assertEquals("oignons", cut.quantityOf("2 à 3 oignons", "fr").orElseThrow().name());
        assertEquals("à 3 oignons", cut.quantityOf("2 à 3 oignons", "de").orElseThrow().name());
    }

    @Test
    void oddNumberSignsAreNoFailure() {
        assertEquals(2F, read("2² Butter").amount());
        assertEquals(0F, read("⅟ Butter").amount());
    }

    private IngredientLine read(String written) {
        return cut.read(written, "de").orElseThrow();
    }
}
