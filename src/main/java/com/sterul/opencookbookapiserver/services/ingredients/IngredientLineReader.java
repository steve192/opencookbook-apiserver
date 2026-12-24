package com.sterul.opencookbookapiserver.services.ingredients;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;
import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;

/**
 * Reads an ingredient line as recipes write it ("1 1/2 EL Butter, weich") into amount, unit, food name and note. Only
 * units the lexicon knows count, so "4er Pack Eier" stays a name. What follows a comma or stands in brackets is a note,
 * part by part, unless the catalogue says the part singles out the food ("Tomaten, passiert" is passata, not tomatoes);
 * a size or an alternative never does.
 */
@Component
public class IngredientLineReader {

    /** The group every amount pattern names. */
    private static final String AMOUNT = "amount";
    private static final Pattern BULLET = Pattern.compile("^[-\\u2013\\u2022*]+\\s*");
    /** "Mehl (ca. 200 g)" */
    private static final Pattern AMOUNT_IN_BRACKETS = Pattern.compile(
            "\\s*\\((?:ca\\.\\s*)?(?<amount>" + Amounts.REGEX + ")\\s*(?<unit>[^()\\d\\s][^()]*)\\)$");
    /** "Käse, ca. 100 g" */
    private static final Pattern AMOUNT_AFTER_COMMA = Pattern.compile(
            "\\s*,\\s*(?:ca\\.\\s*)?(?<amount>" + Amounts.REGEX + ")\\s*(?<unit>[^,\\d\\s][^,]*)$");
    /** The first comma, or a bracket after a space: "Zwiebel(n)" is one word. */
    private static final Pattern NOTE_START = Pattern.compile("\\s*+,\\s*+|\\s++(\\()");
    /** "(14 oz)" of "1 can (14 oz) tomatoes" */
    private static final Pattern BRACKET_AT_START = Pattern.compile("^\\s*+\\((?<content>[^()]*+)\\)");
    /** The amount of "400g" in "3 x 400g cans tomatoes"; its unit follows. */
    private static final Pattern AMOUNT_AT_START = Pattern.compile("^\\s*+(?<amount>" + Amounts.REGEX + ")\\s*+");
    /** The amount of "/ 7.9oz" in "225g / 7.9oz halloumi": the same amount in other units; its unit follows. */
    private static final Pattern SLASHED_AMOUNT_AT_START = Pattern.compile("^\\s*+/\\s*+(?<amount>" + Amounts.REGEX + ")\\s*+");
    /** Bounds the catalogue lookups per line; later parts are note. */
    private static final int JUDGED_NOTE_PARTS = 3;

    private final UnitLexicon unitLexicon;
    private final LineWords lineWords;
    private final CatalogueMatcher matcher;
    private final StatedSizes statedSizes;
    private final Map<String, AmountPatterns> amountPatternsByLanguage;
    private final AmountPatterns amountPatternsOfAnyLanguage;

    public IngredientLineReader(UnitLexicon unitLexicon, LineWords lineWords, CatalogueMatcher matcher,
            StatedSizes statedSizes) {
        this.unitLexicon = unitLexicon;
        this.lineWords = lineWords;
        this.matcher = matcher;
        this.statedSizes = statedSizes;
        this.amountPatternsByLanguage = lineWords.optionalRangeEndByLanguage().entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> amountPatterns(entry.getValue())));
        this.amountPatternsOfAnyLanguage = amountPatterns(lineWords.optionalRangeEndOfAnyLanguage());
    }

    /** @param language the line's, null if unknown */
    private AmountPatterns amountPatternsOf(String language) {
        return language == null ? amountPatternsOfAnyLanguage
                : amountPatternsByLanguage.getOrDefault(language, amountPatternsOfAnyLanguage);
    }

    private AmountPatterns amountPatterns(String rangeEnd) {
        return new AmountPatterns(
                Pattern.compile("^(" + lineWords.amount() + ")" + rangeEnd + "(?:\\s*[x×](?=\\s))?"),
                Pattern.compile("(?:(?<separator>\\s*+[-:\\u2013\\u2014]\\s*+)|\\s++)(?<amount>" + Amounts.REGEX + ")" + rangeEnd
                        + "(?:\\s*+(?<unit>\\p{L}[\\p{L}.]*+(?:\\s++\\p{L}[\\p{L}.]*+){0," + (unitLexicon.longestUnitWords() - 1)
                        + "}))?$"));
    }

    /** @param amount null if the line states none; unit and note are empty where it has none */
    public record IngredientLine(Float amount, String unit, String name, String note) {

        /** As a line of a recipe, its ingredient known by name only. */
        public IngredientNeed toNeed() {
            return IngredientNeed.detached(amount, unit, name, note);
        }
    }

    private record Quantity(Float amount, String unit, String rest) {
    }

    /** @param written as the line has it, for the note: "(14 oz)" gives "14 oz" */
    private record Size(String written, int end) {
    }

    /**
     * @param leading  of a range, the lower bound; "1x Lauch" counts too
     * @param atTheEnd "Mehl 200 g", "Mehl: 1 EL", "Eier - 3"; without a unit or a separator, "Weizenmehl 550" keeps its
     *                 number
     */
    private record AmountPatterns(Pattern leading, Pattern atTheEnd) {
    }

    /**
     * @param language likely language of the line, as linking uses; null if unknown
     * @return empty where the line names no ingredient ("200 g")
     */
    public Optional<IngredientLine> read(String written, String language) {
        var text = withoutBullet(written);
        var quantity = quantityIn(text, amountPatternsOf(language)).orElse(new Quantity(null, "", text));
        var named = named(quantity.amount(), quantity.unit(), quantity.rest(), language);
        // "Prise" alone: the word is the name
        return named.isEmpty() && quantity.amount() == null ? named(null, "", text, language) : named;
    }

    /**
     * For sources that give amount and unit apart, as Chefkoch and the scan do.
     *
     * @param note what the source says beside the name, as "weich" or "(Type 405)"; may be blank
     */
    public Optional<IngredientLine> read(Float amount, String unit, String name, String note, String language) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        var extra = note == null ? "" : IngredientNames.withoutEnclosingBrackets(withoutSeparatorsAtTheEnds(note));
        var tidyUnit = unit == null ? "" : IngredientNames.tidy(unit);
        var written = IngredientNames.tidy(written(name, extra));
        var withoutConnector = amount == null && tidyUnit.isEmpty() ? written : lineWords.withoutConnector(written);
        return named(amount, tidyUnit, withoutConnector, language);
    }

    /** A line's name and note as written: "Butter, weich". */
    public static String written(String name, String note) {
        return note.isEmpty() ? name : name + ", " + note;
    }

    /**
     * The amount and unit a name holds ("200g Schmelzkäse"); the rest stays the name, notes and all.
     *
     * @param language the owner's, null where the account has none
     * @return empty where the name holds neither, or nothing besides them
     */
    public Optional<IngredientLine> quantityOf(String name, String language) {
        return quantityIn(withoutBullet(name), amountPatternsOf(language))
                .map(quantity -> new IngredientLine(quantity.amount(), quantity.unit(),
                        withoutSeparatorsAtTheEnds(quantity.rest()), ""))
                .filter(line -> !line.name().isEmpty());
    }

    private Optional<Quantity> quantityIn(String text, AmountPatterns patterns) {
        return leading(text, patterns.leading()).or(() -> trailing(text, patterns.atTheEnd()))
                .map(quantity -> new Quantity(quantity.amount(), quantity.unit(), lineWords.withoutConnector(quantity.rest())));
    }

    private Optional<Quantity> leading(String text, Pattern leadingAmount) {
        String writtenAmount = null;
        var rest = text;
        var amountMatch = leadingAmount.matcher(text);
        // "un peu" is a unit, not the number "un"
        if (amountMatch.find() && unitAt(text).isEmpty()) {
            writtenAmount = amountMatch.group(1);
            rest = text.substring(amountMatch.end());
        }
        var size = sizeBeforeUnit(rest);
        if (size.isPresent()) {
            rest = rest.substring(size.get().end());
        }
        var unit = unitAt(rest.trim());
        var amount = writtenAmount == null ? null : lineWords.parse(writtenAmount, unit.filter(this::countsInThousands).isPresent());
        // "200g", but not "4er Pack"
        if (amount != null && unit.isEmpty() && size.isEmpty() && touchesTheAmount(rest)) {
            return Optional.empty();
        }
        if (unit.isPresent()) {
            rest = rest.trim().substring(unit.get().length());
            if (size.isEmpty()) {
                size = sizeAfterUnit(rest);
                if (size.isPresent()) {
                    rest = rest.substring(size.get().end());
                }
            }
        } else if (amount == null) {
            return Optional.empty();
        }
        return Optional.of(withAddition(amount, unit.map(IngredientLineReader::withoutComma).orElse(""), size, rest));
    }

    /**
     * The size goes to the note, and so does an addition in another unit ("1/2 cup plus 2 tbsp"); one in the same
     * unit adds up ("1/4 c. plus 1/2 c.").
     */
    private Quantity withAddition(Float amount, String unit, Optional<Size> size, String rest) {
        var addition = amount == null || unit.isEmpty() ? Optional.<Addition>empty() : additionAt(rest);
        var name = addition.map(added -> rest.substring(added.end())).orElse(rest).trim();
        if (addition.isPresent() && sameUnit(unit, addition.get().unit())) {
            // Each amount's size or other measure would say less than the sum
            return new Quantity(amount + addition.get().amount(), unit, name);
        }
        var note = Stream.of(size.map(Size::written), addition.map(Addition::written))
                .flatMap(Optional::stream)
                .collect(Collectors.joining(", "));
        return new Quantity(amount, unit, name.isEmpty() ? "" : written(name, note));
    }

    /**
     * @param written as the line has it: "plus 2 tablespoons"
     * @param end     where it ends in the text, after a size of its own ("plus 3 c. (360 g.)")
     */
    private record Addition(float amount, String unit, String written, int end) {
    }

    /** "plus 2 tablespoons" of "1/2 cup plus 2 tablespoons cheese"; empty where no amount with a unit is added. */
    private Optional<Addition> additionAt(String text) {
        var match = lineWords.addition().matcher(text);
        if (!match.find()) {
            return Optional.empty();
        }
        var unitStart = match.end();
        return unitAt(text.substring(unitStart)).map(unit -> {
            var end = unitStart + unit.length();
            var written = text.substring(0, end).trim();
            var size = sizeAfterUnit(text.substring(end));
            return new Addition(lineWords.parse(match.group(AMOUNT), countsInThousands(unit)), withoutComma(unit), written,
                    size.map(stated -> end + stated.end()).orElse(end));
        });
    }

    private boolean sameUnit(String unit, String other) {
        var key = unitLexicon.resolve(unit).map(CatalogueDataset.Unit::key);
        return key.isPresent() && key.equals(unitLexicon.resolve(other).map(CatalogueDataset.Unit::key));
    }

    /** "(15 oz)" of "2 (15 oz) cans chickpeas", "400g" of "3 x 400g cans tomatoes"; the note takes it. */
    private Optional<Size> sizeBeforeUnit(String text) {
        return bracketAtStart(text).or(() -> measureAtStart(text, AMOUNT_AT_START)
                .filter(size -> unitAt(text.substring(size.end()).trim()).isPresent()));
    }

    /** "(14 oz)" of "1 can (14 oz) tomatoes", "/ 3 tbsp" of "50 g / 3 tbsp butter"; the note takes it. */
    private Optional<Size> sizeAfterUnit(String text) {
        return bracketAtStart(text).or(() -> measureAtStart(text, SLASHED_AMOUNT_AT_START));
    }

    private Optional<Size> bracketAtStart(String text) {
        var match = BRACKET_AT_START.matcher(text);
        return match.find() && statedSizes.isSize(match.group("content"))
                ? Optional.of(new Size(match.group("content"), match.end()))
                : Optional.empty();
    }

    /** An amount and the longest unit after it: "3 c. à soupe" of "/ 3 c. à soupe de beurre". */
    private Optional<Size> measureAtStart(String text, Pattern amountPattern) {
        var match = amountPattern.matcher(text);
        if (!match.find()) {
            return Optional.empty();
        }
        return unitAt(text.substring(match.end()))
                .map(unit -> new Size(text.substring(match.start(AMOUNT), match.end() + unit.length()),
                        match.end() + unit.length()))
                .filter(size -> statedSizes.isSize(size.written()));
    }

    private Optional<Quantity> trailing(String text, Pattern amountAtTheEnd) {
        return inBrackets(text, AMOUNT_IN_BRACKETS)
                .or(() -> inBrackets(text, AMOUNT_AFTER_COMMA))
                .or(() -> atTheEnd(text, amountAtTheEnd));
    }

    private Optional<Quantity> inBrackets(String text, Pattern pattern) {
        var match = pattern.matcher(text);
        if (!match.find()) {
            return Optional.empty();
        }
        var unit = match.group("unit").trim();
        return unitLexicon.isKnownUnit(unit)
                ? Optional.of(new Quantity(Amounts.parse(match.group(AMOUNT), countsInThousands(unit)), unit,
                        text.substring(0, match.start())))
                : Optional.empty();
    }

    private Optional<Quantity> atTheEnd(String text, Pattern amountAtTheEnd) {
        var match = amountAtTheEnd.matcher(text);
        // A name starting with a digit ("7-Up") is no name before an amount
        if (!match.find() || match.start() == 0 || Character.isDigit(text.charAt(0))) {
            return Optional.empty();
        }
        var unit = match.group("unit");
        var isAmount = unit == null ? match.group("separator") != null : unitLexicon.isKnownUnit(unit);
        if (!isAmount) {
            return Optional.empty();
        }
        return Optional.of(new Quantity(Amounts.parse(match.group(AMOUNT), unit != null && countsInThousands(unit)), unit == null ? "" : unit,
                text.substring(0, match.start())));
    }

    /** The line's own food, and an addition or alternative after it as the last note: "olive oil, plus extra". */
    private Optional<IngredientLine> named(Float amount, String unit, String rest, String language) {
        var parts = IngredientNames.splitOutsideBrackets(withoutSeparatorsAtTheEnds(rest), lineWords.extraStart());
        var own = parts.isEmpty() ? Optional.<IngredientLine>empty() : ownFood(amount, unit, parts.getFirst(), language);
        if (parts.size() < 2 || own.isEmpty()) {
            return own;
        }
        var line = own.get();
        var extra = String.join(" ", parts.subList(1, parts.size()));
        return Optional.of(new IngredientLine(amount, unit, line.name(),
                line.note().isEmpty() ? extra : line.note() + ", " + extra));
    }

    private Optional<IngredientLine> ownFood(Float amount, String unit, String rest, String language) {
        var text = withoutSeparatorsAtTheEnds(rest);
        var noteStart = NOTE_START.matcher(text);
        if (!noteStart.find()) {
            return text.isEmpty() ? Optional.empty() : Optional.of(new IngredientLine(amount, unit, text, ""));
        }
        var name = withoutSeparatorsAtTheEnds(text.substring(0, noteStart.start()));
        if (name.isEmpty()) {
            return Optional.empty();
        }
        var note = text.substring(noteStart.end());
        var parts = IngredientNames.commaParts(noteStart.group(1) == null ? note : note.replaceFirst("\\)", ""));
        if (parts.isEmpty()) {
            return Optional.of(new IngredientLine(amount, unit, name, ""));
        }
        var nameParts = new ArrayList<>(List.of(name));
        var noteParts = new ArrayList<String>();
        var food = foodOf(name, language);
        var judged = parts.subList(0, Math.min(parts.size(), JUDGED_NOTE_PARTS));
        for (var part : judged) {
            // A size or an alternative never singles out a food: "Tomaten, 400 g" are tomatoes, "dill (or parsley)" dill
            if (statedSizes.isSize(part) || lineWords.isAlternative(part)) {
                noteParts.add(part);
                continue;
            }
            // A part singles out the food where the name with it links to another one
            var foodWithPart = foodOf(written(String.join(", ", nameParts), part), language);
            if (foodWithPart.isPresent() && !foodWithPart.equals(food)) {
                nameParts.add(part);
                food = foodWithPart;
            } else {
                noteParts.add(part);
            }
        }
        noteParts.addAll(parts.subList(judged.size(), parts.size()));
        // Where every part names the food, the name stays as written: "Spinat (TK)"
        return Optional.of(noteParts.isEmpty()
                ? new IngredientLine(amount, unit, text, "")
                : new IngredientLine(amount, unit, String.join(", ", nameParts), String.join(", ", noteParts)));
    }

    /** None while the catalogue is not ready. */
    private Optional<String> foodOf(String name, String language) {
        return matcher.match(name, language).map(MatchCandidate::foodKey);
    }

    /** The longest known unit the tidied text starts with; "g" of "225g/ 7.9oz" too. */
    private Optional<String> unitAt(String text) {
        var longest = unitLexicon.longestUnitWords();
        var words = text.split(" ", longest + 1);
        for (var count = Math.min(longest, words.length); count > 0; count--) {
            var candidate = String.join(" ", Arrays.copyOf(words, count));
            if (!candidate.isEmpty() && unitLexicon.isKnownUnit(withoutComma(candidate))) {
                return Optional.of(candidate);
            }
        }
        // "g" of "225g/ 7.9oz", but no unit of "Bund/Topf"
        var slash = words[0].indexOf('/');
        return slash > 0 && unitLexicon.isKnownUnit(words[0].substring(0, slash))
                && SLASHED_AMOUNT_AT_START.matcher(text.substring(slash)).find()
                ? Optional.of(words[0].substring(0, slash))
                : Optional.empty();
    }

    private boolean countsInThousands(String unit) {
        return unitLexicon.resolve(withoutComma(unit)).filter(CatalogueDataset.Unit::countsInThousands).isPresent();
    }

    private static String withoutBullet(String written) {
        return BULLET.matcher(IngredientNames.tidy(written)).replaceFirst("");
    }

    private static boolean touchesTheAmount(String rest) {
        return !rest.isEmpty() && !Character.isWhitespace(rest.charAt(0)) && rest.charAt(0) != ',';
    }

    /** A loop rather than a regex: "[\s,]+$" backtracks quadratically on long runs of separators. */
    private static String withoutSeparatorsAtTheEnds(String text) {
        var start = 0;
        var end = text.length();
        while (start < end && isSeparator(text.charAt(start))) {
            start++;
        }
        while (end > start && isSeparator(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isSeparator(char character) {
        return character == ',' || character == ' ';
    }

    private static String withoutComma(String unit) {
        return unit.endsWith(",") ? unit.substring(0, unit.length() - 1) : unit;
    }
}
