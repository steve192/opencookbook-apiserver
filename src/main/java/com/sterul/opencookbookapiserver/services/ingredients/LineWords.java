package com.sterul.opencookbookapiserver.services.ingredients;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

/**
 * The words lines join amount, unit and name with, from the lexicons of all languages: a line may be in any of them
 * ("une gousse d'ail", "2 à 3 oignons", "200 g de farine"). Only where languages disagree on a word does the line's
 * language decide: "2 à 150 g" is two pieces of 150 g in German.
 */
@Component
public class LineWords {

    private static final String DASHES = "[-\\u2013]";
    /** Adds in every language. */
    private static final String PLUS_SIGN = "\\+";

    private final Map<String, Float> numbers;
    private final String amount;
    private final Set<String> perPieceWords;
    private final Map<String, String> optionalRangeEndByLanguage;
    private final String optionalRangeEndOfAnyLanguage;
    private final Pattern connector;
    private final Pattern addition;
    private final Pattern extraStart;
    private final Pattern alternative;

    public LineWords(CatalogueDatasetReader reader) {
        var lexicons = reader.lexicons().lexicons();
        var byWord = new HashMap<String, Float>();
        lexicons.forEach(lexicon -> lexicon.numbers().forEach((word, value) -> byWord.put(lower(word), value.floatValue())));
        numbers = Map.copyOf(byWord);
        amount = "(?:" + Amounts.REGEX + "|(?iu:" + anyOf(numbers.keySet().stream()) + ")(?!\\p{L}))";
        var rangeWords = lowered(lexicons.stream().flatMap(lexicon -> lexicon.rangeWords().stream()));
        perPieceWords = lowered(lexicons.stream().flatMap(lexicon -> lexicon.perPieceWords().stream()));
        optionalRangeEndByLanguage = lexicons.stream().collect(Collectors.toUnmodifiableMap(CatalogueDataset.Lexicon::language,
                lexicon -> optionalRangeEnd(rangeWords, lowered(lexicon.perPieceWords().stream()))));
        optionalRangeEndOfAnyLanguage = optionalRangeEnd(rangeWords, perPieceWords);
        connector = connectorPattern(lexicons.stream().flatMap(lexicon -> lexicon.connectors().stream()));
        var additionWords = anyOf(lexicons.stream().flatMap(lexicon -> lexicon.additionWords().stream()));
        var plus = "(?:" + PLUS_SIGN + "|(?iu:" + additionWords + ")(?=\\s))";
        addition = Pattern.compile("^\\s*+" + plus + "\\s*+(?<amount>" + amount + ")\\s*+");
        var alternativeWords = "(?iu:" + anyOf(lexicons.stream().flatMap(lexicon -> lexicon.alternativeWords().stream())) + ")";
        extraStart = Pattern.compile("\\s++(?=" + plus + "|" + alternativeWords + "\\s++" + amount + "(?=[\\s\\p{L}]))");
        alternative = Pattern.compile("^[\\s(]*+" + alternativeWords + "\\s");
    }

    /** One amount, in digits or as a number word. */
    String amount() {
        return amount;
    }

    /**
     * After an amount, the rest of a range ("-3" of "2-3", "à 3" of "2 à 3"), or nothing: per language, every range word
     * but those the language says a size per piece with.
     */
    Map<String, String> optionalRangeEndByLanguage() {
        return optionalRangeEndByLanguage;
    }

    /** For a line in no known language: a word whose meaning differs between languages joins no range. */
    String optionalRangeEndOfAnyLanguage() {
        return optionalRangeEndOfAnyLanguage;
    }

    /** Whether the word says that a size is per piece: "à" of "à 150 g". */
    boolean isPerPiece(String word) {
        return perPieceWords.contains(lower(word));
    }

    /** "plus 2 " of "plus 2 tbsp sugar", its amount as the group "amount"; the unit follows. */
    Pattern addition() {
        return addition;
    }

    /**
     * The space before the part of a name that is not the line's food: an addition ("plus extra to serve") or an
     * alternative with its own amount ("or 1 cup cheddar"). "frozen or fresh cranberries" is one food.
     */
    Pattern extraStart() {
        return extraStart;
    }

    /** Whether the part offers another food in place of the line's: "or parsley", also in brackets of its own. */
    boolean isAlternative(String part) {
        return alternative.matcher(part).find();
    }

    /**
     * @param inThousands as {@link Amounts#parse(String, boolean)}
     * @throws NumberFormatException if it is no amount
     */
    float parse(String written, boolean inThousands) {
        var number = numbers.get(lower(written.trim()));
        return number != null ? number : Amounts.parse(written, inThousands);
    }

    /** The name without the connector it starts with: "farine" of "de farine", "huile" of "d'huile". */
    String withoutConnector(String name) {
        return connector.matcher(name).replaceFirst("");
    }

    private String optionalRangeEnd(Set<String> rangeWords, Set<String> perPieceWords) {
        var joiningWords = anyOf(rangeWords.stream().filter(word -> !perPieceWords.contains(word)));
        return "(?:\\s*+(?:" + DASHES + "|(?iu:" + joiningWords + ")(?=\\s))\\s*+" + amount + ")?+";
    }

    private static Set<String> lowered(Stream<String> words) {
        return words.map(LineWords::lower).collect(Collectors.toUnmodifiableSet());
    }

    /** An alternation in no order: what follows it must end the word, or "une" is read as "un". */
    private static String anyOf(Stream<String> words) {
        return lowered(words).stream().map(Pattern::quote).collect(Collectors.joining("|"));
    }

    /** A connector ending in an apostrophe joins the next word ("d'huile"); any other is a word of its own. */
    private static Pattern connectorPattern(Stream<String> connectors) {
        var alternatives = lowered(connectors).stream()
                .map(word -> word.endsWith("'")
                        ? Pattern.quote(word.substring(0, word.length() - 1)) + "['\\u2019]"
                        : Pattern.quote(word) + "\\s++")
                .collect(Collectors.joining("|"));
        return Pattern.compile("^\\s*+(?:" + alternatives + ")(?=\\p{L})", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static String lower(String word) {
        return word.toLowerCase(Locale.ROOT);
    }
}
