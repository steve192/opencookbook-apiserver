package com.sterul.opencookbookapiserver.services.catalogue.dataset;

import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;

/** Records mirroring the core files in src/main/resources/catalogue; feature facts files are read by their features. */
public final class CatalogueDataset {

    private CatalogueDataset() {
    }

    public record Manifest(String label, String checksum, List<String> files, List<String> languages, int foods,
            List<Attribution> attributions, List<SourceRelease> sources) {
    }

    public record Attribution(String source, String name, String homepage, String text, String license, String licenseUrl) {
    }

    public record SourceRelease(String source, String release, String file, String sha256) {
    }

    public record Catalogue(List<Food> foods) {
    }

    /**
     * @param dietClass VEGAN, VEGETARIAN or MEAT; see catalogue-data/curation/diet-classes.yaml
     * @param icon an icon name the app bundles, Fluent Emoji or CookPal's own; null shows the aisle's
     */
    public record Food(String key, String variantOf, Source source, List<String> states, boolean negligible,
            String dietClass, Float densityGPerMl, Nutrients nutrients, List<Name> names, List<Portion> portions,
            Aisle aisle, String icon) {

        public Food {
            states = states == null ? List.of() : states;
            names = names == null ? List.of() : names;
            portions = portions == null ? List.of() : portions;
        }
    }

    public record Source(String type, String code, String name) {
    }

    public record NonFoodItems(List<NonFoodItem> items) {
    }

    /** Sold next to food, and named by no food: toilet paper, detergent. */
    public record NonFoodItem(String key, Aisle aisle, String icon, List<Name> names) {
    }

    public record Nutrients(Float energyKcal, Float energyKj, Float fat, Float saturatedFat, Float carbohydrates,
            Float sugar, Float fibre, Float protein, Float salt, Float water) {
    }

    public record Name(String language, String name, boolean display) {
    }

    public record Portion(String unit, float grams, String origin) {
    }

    public record Units(List<Unit> units) {
    }

    /**
     * @param typicalGrams what a container usually holds, for foods without an own portion
     * @param packaging    what a food is sold in: a size stated beside it is one package's ("3 (8 oz) packages")
     */
    public record Unit(String key, UnitKind kind, Float grams, Float millilitres, String sizeOf, Float factor,
            Float typicalGrams, Float typicalMillilitres, boolean packaging) {

        /** Grams, milligrams and millilitres: amounts in them run into thousands, so "1.000 g" is a thousand. */
        public boolean countsInThousands() {
            return kind == UnitKind.MASS && grams != null && grams <= 1
                    || kind == UnitKind.VOLUME && millilitres != null && millilitres <= 1;
        }

        /** A can, jar or bottle, whose label counts the liquid a recipe may drain off. */
        public boolean isContainer() {
            return typicalGrams != null || typicalMillilitres != null;
        }

        /** One of it is as big as the package of the product. */
        public boolean isPackage() {
            return isContainer() || packaging;
        }
    }

    public enum UnitKind {
        MASS, VOLUME, COUNT, PINCH, VAGUE
    }

    public record States(List<State> states) {
    }

    public record State(String key, String kind, boolean unprepared) {
    }

    public record Lexicons(List<Lexicon> lexicons) {
    }

    /**
     * @param sparingUses  phrases for ingredients used only a little ("für die Form")
     * @param descriptions words saying how a food is cut or served ("gehackt"), not what it is
     * @param connectors   words between a line's amount or unit and its name ("de" in "200 g de farine")
     * @param numbers      number words a line may start with ("une gousse d'ail")
     * @param rangeWords   words joining the ends of an amount range ("2 à 3")
     * @param alternativeWords words starting an alternative with its own amount ("or 1 cup cheddar")
     * @param additionWords    words adding to an amount ("1/2 cup plus 2 tbsp") or starting a note ("plus extra")
     * @param perPieceWords    words saying a stated size is per piece ("je 150 g")
     * @param commonUnits      units offered first where one is chosen, by key, in this order
     */
    public record Lexicon(String language, Map<String, List<String>> units, Map<String, List<String>> states,
            List<String> sparingUses, List<String> descriptions,
            List<String> connectors, Map<String, Double> numbers, List<String> rangeWords,
            List<String> alternativeWords, List<String> additionWords, List<String> perPieceWords,
            List<String> commonUnits) {

        public Lexicon {
            units = units == null ? Map.of() : units;
            states = states == null ? Map.of() : states;
            sparingUses = sparingUses == null ? List.of() : sparingUses;
            descriptions = descriptions == null ? List.of() : descriptions;
            connectors = connectors == null ? List.of() : connectors;
            numbers = numbers == null ? Map.of() : numbers;
            rangeWords = rangeWords == null ? List.of() : rangeWords;
            alternativeWords = alternativeWords == null ? List.of() : alternativeWords;
            additionWords = additionWords == null ? List.of() : additionWords;
            perPieceWords = perPieceWords == null ? List.of() : perPieceWords;
            commonUnits = commonUnits == null ? List.of() : commonUnits;
        }
    }
}
