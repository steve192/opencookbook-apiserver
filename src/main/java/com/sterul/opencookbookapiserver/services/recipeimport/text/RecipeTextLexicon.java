package com.sterul.opencookbookapiserver.services.recipeimport.text;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import tools.jackson.databind.json.JsonMapper;

/**
 * The words the text reader knows, from {@code languages/xx/recipe-text.json} of every language: a caption may be in
 * any of them. Entries are case-insensitive regular expressions; an apostrophe in one matches both apostrophes.
 * Units come from UnitLexicon.
 */
final class RecipeTextLexicon {

    /** One language's words, as in its file. */
    record Words(List<String> ingredientHeadings, List<String> forWords, List<String> needPhrases,
            List<String> stepHeadings, List<String> stepWords, List<String> groupStarts, List<String> callsToAction,
            List<String> closers, List<String> greetings, List<String> teasers, List<String> nutrients,
            List<String> energyWords, List<String> nutritionHeadings, List<String> approximately,
            List<String> servingWords, List<String> yieldWords, List<String> lengthUnits) {
    }

    private static final String FILES = "classpath*:languages/*/recipe-text.json";
    private static final List<Words> LANGUAGES = load();
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final String APOSTROPHE = "['\\u2019]";

    /** "Zutaten", "Ingredients (4 servings)", "Zutaten für den Teig". */
    private static final Pattern INGREDIENT_HEADING = Pattern.compile(
            any(Words::ingredientHeadings) + "(?:\\s*\\(.*\\)|\\s+" + any(Words::forWords) + "\\s.*)?", FLAGS);
    /** "Du brauchst:", "Here's what you'll need:", "Für 6 Waffeln benötigst du:". */
    private static final Pattern NEED = Pattern.compile("\\b" + any(Words::needPhrases) + "\\b", FLAGS);
    private static final int MAX_NEED_HEADING_WORDS = 8;

    private static final Pattern STEP_HEADING = Pattern.compile(any(Words::stepHeadings) + "(?:\\s*\\(.*\\))?", FLAGS);
    /** "1.", "2)", "Step 3:" but not "1.5 tbsp". */
    private static final Pattern NUMBERED = Pattern.compile(
            "^(?:" + any(Words::stepWords) + "\\s*\\d{1,2}\\s*[.):]?|\\d{1,2}[.)](?!\\d))\\s*(.*)$", FLAGS);

    /** "Für die Sauce", "For the dough", "Zum Dämpfen". */
    private static final Pattern GROUP_START = Pattern.compile("^" + any(Words::groupStarts) + "\\s", FLAGS);

    private static final Pattern CALL_TO_ACTION = Pattern.compile(
            "whatsapp|" + any(Words::callsToAction), FLAGS);

    private static final Pattern CLOSER = Pattern.compile("^" + any(Words::closers) + "\\b", FLAGS);
    private static final Pattern GREETING = Pattern.compile(
            any(Words::greetings) + "(?:\\s+\\p{L}+){0,3}\\s*[,!.]?", FLAGS);
    /** "Hier kommt das Rezept", "Recipe below". */
    private static final Pattern TEASER = Pattern.compile("\\b" + any(Words::teasers) + "\\b", FLAGS);

    private static final String NUTRIENT = "(?:kcal|" + any(Words::nutrients) + ")";
    private static final String NUMBER = "\\d+(?:[.,]\\d+)?";
    /** "76g Protein", "Kalorien 562", "522 Calories". */
    private static final Pattern NUTRITION_FACT = Pattern.compile(
            NUMBER + "\\s*(?:g|mg|kcal|cal)?\\s*" + NUTRIENT + "\\b|\\b" + NUTRIENT + "\\s*:?\\s*" + NUMBER
                    + "\\s*(?:g|mg|kcal)?",
            FLAGS);
    private static final Pattern ENERGY = Pattern.compile("kcal|" + any(Words::energyWords), FLAGS);
    private static final Pattern NUTRITION_HEADING = Pattern.compile("^" + any(Words::nutritionHeadings) + "\\b", FLAGS);
    private static final int MAX_NUTRITION_HEADING_WORDS = 6;
    /** "All for 522 Calories" */
    private static final int MAX_WORDS_BESIDE_NUTRITION = 2;

    private static final String APPROXIMATELY = "(?:" + any(Words::approximately) + "\\s*)?";
    private static final String SERVING_WORD = any(Words::servingWords);
    private static final List<Pattern> SERVINGS = List.of(
            Pattern.compile("\\b" + any(Words::forWords) + "\\s+" + APPROXIMATELY + "(\\d{1,3})\\s+" + SERVING_WORD + "\\b",
                    FLAGS),
            Pattern.compile("\\b" + any(Words::yieldWords) + "\\s+" + APPROXIMATELY + "(\\d{1,3})\\b", FLAGS),
            Pattern.compile("\\b(\\d{1,3})\\s+" + SERVING_WORD + "\\b", FLAGS));
    private static final Pattern WHOLE_NUMBER = Pattern.compile(
            "(?<![\\d.,/])(\\d{1,3})(?![\\d.,/])(?!\\s*(?:cm|mm|" + any(Words::lengthUnits) + ")\\b)", FLAGS);

    private RecipeTextLexicon() {
    }

    /** @param inline after the colon: "Du brauchst: 200 g Joghurt, 1 EL Honig" */
    record Heading(String label, String inline) {
    }

    static Optional<Heading> ingredientHeading(String line) {
        var heading = heading(line);
        var label = heading.label();
        var isHeading = INGREDIENT_HEADING.matcher(label).matches()
                || (NEED.matcher(label).find() && Lines.wordCount(label) <= MAX_NEED_HEADING_WORDS && line.contains(":"));
        return isHeading ? Optional.of(heading) : Optional.empty();
    }

    /** With whatever follows its colon: "So geht's: Alles verrühren." */
    static Optional<String> stepHeading(String line) {
        var heading = heading(line);
        return STEP_HEADING.matcher(heading.label()).matches() ? Optional.of(heading.inline()) : Optional.empty();
    }

    /** The step after its number: "Step 3: Bake" gives "Bake". */
    static Optional<String> numbered(String line) {
        var matcher = NUMBERED.matcher(Lines.withoutBullet(line));
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    static boolean startsAGroup(String line) {
        return GROUP_START.matcher(Lines.withoutBullet(line)).find();
    }

    static boolean isCallToAction(String text) {
        return CALL_TO_ACTION.matcher(text).find();
    }

    static boolean isCloser(String text) {
        return CLOSER.matcher(Lines.withoutBullet(text)).find();
    }

    static boolean isGreeting(String line) {
        return GREETING.matcher(Lines.withoutBullet(line)).matches();
    }

    static boolean isTeaser(String text) {
        return TEASER.matcher(text).find();
    }

    static boolean isNutritionHeading(String line) {
        var text = Lines.withoutBullet(line);
        return NUTRITION_HEADING.matcher(text).find() && Lines.wordCount(text) <= MAX_NUTRITION_HEADING_WORDS;
    }

    /** One fact alone counts only for energy or below a nutrition heading: "200 g Zucker" is no fact. */
    static boolean isNutritionLine(String line, boolean belowNutritionHeading) {
        var text = Lines.withoutBullet(line);
        var facts = NUTRITION_FACT.matcher(text).results().toList();
        if (facts.isEmpty()) {
            return false;
        }
        var beside = NUTRITION_FACT.matcher(text).replaceAll(" ").replaceAll("[^\\p{L}\\s]", " ");
        var counts = facts.size() > 1 || belowNutritionHeading || ENERGY.matcher(text).find();
        return counts && Lines.wordCount(beside) <= MAX_WORDS_BESIDE_NUTRITION;
    }

    /** "Zutaten (für 4 Portionen)", "Ingredients (makes 6)", "Zutaten für 8 Gläser" */
    static Optional<Integer> servingsInHeading(String label) {
        var matcher = WHOLE_NUMBER.matcher(label);
        return matcher.find() ? Optional.of(Integer.parseInt(matcher.group(1))) : Optional.empty();
    }

    static Optional<Integer> servings(String line) {
        return SERVINGS.stream()
                .map(pattern -> pattern.matcher(line))
                .filter(Matcher::find)
                .map(matcher -> Integer.parseInt(matcher.group(1)))
                .findFirst();
    }

    private static Heading heading(String line) {
        var text = Lines.withoutBullet(line);
        var colon = text.indexOf(':');
        var label = colon < 0 ? text : text.substring(0, colon);
        var inline = colon < 0 ? "" : text.substring(colon + 1);
        // "Steps :-" has nothing after its colon but the dash.
        return new Heading(label.trim(), inline.replaceFirst("^[\\s\\-]+", "").trim());
    }

    /** The entries of every language as one alternation. */
    private static String any(Function<Words, List<String>> entries) {
        return LANGUAGES.stream()
                .flatMap(words -> entries.apply(words).stream())
                .distinct()
                .map(entry -> entry.replace("'", APOSTROPHE))
                .collect(Collectors.joining("|", "(?:", ")"));
    }

    private static List<Words> load() {
        var json = JsonMapper.builder().build();
        try {
            var files = new PathMatchingResourcePatternResolver().getResources(FILES);
            var languages = new ArrayList<Words>();
            for (var file : Arrays.stream(files).sorted(Comparator.comparing(Resource::getDescription)).toList()) {
                try (var stream = file.getInputStream()) {
                    languages.add(json.readValue(stream, Words.class));
                }
            }
            return List.copyOf(languages);
        } catch (IOException exception) {
            throw new UncheckedIOException("The recipe text words cannot be read", exception);
        }
    }
}
