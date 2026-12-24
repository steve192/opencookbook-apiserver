package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.core.KeywordTokenizerFactory;
import org.apache.lucene.analysis.core.StopFilterFactory;
import org.apache.lucene.analysis.custom.CustomAnalyzer;
import org.apache.lucene.analysis.miscellaneous.ASCIIFoldingFilter;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.util.ClasspathResourceLoader;
import org.apache.lucene.util.ResourceLoader;
import org.springframework.core.io.ClassPathResource;

import tools.jackson.databind.json.JsonMapper;

/**
 * Normalises, tokenises and stems the names of one language, as its {@code languages/xx/text-analysis.json}
 * says. Adding a language adds that file; its filters are Lucene's own, by their names.
 */
final class TextAnalysis {

    private static final String SETTINGS = "languages/{language}/text-analysis.json";

    private static final Pattern BRACKETS = Pattern.compile("\\(([^)]*)\\)|\\[([^]]*)]");
    private static final Pattern APOSTROPHES = Pattern.compile("['’]");
    /** Letters-only words; an apostrophe inside one stays for the languages that elide ("d'amande"). */
    private static final Pattern WORD_AS_WRITTEN = Pattern.compile("\\p{L}++(?:['’]\\p{L}++)*+");
    /** Apostrophes stay inside words until the word filters ran, which may need them ("l'huile"). */
    private static final Pattern TOKENS = Pattern.compile(WORD_AS_WRITTEN.pattern() + "|\\d+(?:[.,]\\d+)?");
    /** "Zwiebel(n)", "Ei(er)", "Tomate/n". */
    private static final Pattern PLURAL_MARKERS = Pattern.compile("(?<=\\p{L})(?:\\(\\p{L}{1,3}\\)|/\\p{L}{1,2}(?!\\p{L}))");
    private static final int GRAM_LENGTH = 3;
    /** Shorter words are too alike to tell a typo from another word. */
    private static final int SHORTEST_TYPO_WORD = 5;
    private static final int LONGEST_WORD_WITH_ONE_TYPO = 9;
    private static final String FILTER_NAME = "name";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ResourceLoader LUCENE_RESOURCES = new ClasspathResourceLoader(TextAnalysis.class.getClassLoader());

    /**
     * @param stopwords     parameters of Lucene's stop filter; without "words" its English default set
     * @param stemmers      chains of Lucene token filters, each giving one stem of a word; none compares words as written
     * @param wordFilters   Lucene token filters for each word as written, before its apostrophes go ("elision")
     * @param loanwordsFrom languages whose words this one takes into its compounds ("Burgerbrötchen")
     */
    record Settings(Map<String, String> stopwords, List<List<Map<String, String>>> stemmers,
            List<Map<String, String>> wordFilters, List<String> loanwordsFrom) {
    }

    private final String language;
    private final Set<String> stopwords;
    private final List<Analyzer> stemmers;
    private final Optional<Analyzer> wordFilter;
    private final List<String> loanwordsFrom;

    private TextAnalysis(String language, Settings settings) {
        this.language = language;
        this.loanwordsFrom = List.copyOf(settings.loanwordsFrom());
        this.stopwords = foldedStopwords(settings.stopwords());
        this.stemmers = settings.stemmers().stream().map(TextAnalysis::singleWordAnalyzer).toList();
        this.wordFilter = settings.wordFilters().isEmpty() ? Optional.empty() : Optional.of(singleWordAnalyzer(settings.wordFilters()));
    }

    /** Fails for a language without settings: every catalogue language needs them. */
    static TextAnalysis of(String language) {
        var location = SETTINGS.replace("{language}", language);
        var resource = new ClassPathResource(location);
        if (!resource.exists()) {
            throw new IllegalStateException("The catalogue language " + language + " has no " + location);
        }
        try (var stream = resource.getInputStream()) {
            return new TextAnalysis(language, JSON.readValue(stream, Settings.class));
        } catch (IOException exception) {
            throw new UncheckedIOException(location + " cannot be read", exception);
        }
    }

    String language() {
        return language;
    }

    List<String> loanwordsFrom() {
        return loanwordsFrom;
    }

    /** Lower-case words with their accents and straight apostrophes, for lookups that keep them; hyphens separate words. */
    static List<String> wordsAsWritten(String name) {
        return WORD_AS_WRITTEN.matcher(normalized(name).toLowerCase(Locale.ROOT)).results()
                .map(word -> APOSTROPHES.matcher(word.group()).replaceAll("'"))
                .toList();
    }

    /** Words and numbers of a typed name, brackets included, plural markers removed. */
    List<String> typedWords(String name) {
        return tokens(PLURAL_MARKERS.matcher(normalized(name)).replaceAll(""));
    }

    /** Splits a catalogue name into words and qualifiers (numbers, bracketed words); hyphens separate words. */
    CataloguedWords cataloguedWords(String name) {
        var text = normalized(name);
        var qualifiers = new ArrayList<String>();
        var brackets = BRACKETS.matcher(text);
        while (brackets.find()) {
            qualifiers.addAll(tokens(Objects.requireNonNullElse(brackets.group(1), brackets.group(2))));
        }
        var outside = BRACKETS.matcher(text).replaceAll(" ");
        var words = new ArrayList<String>();
        for (var token : tokens(outside)) {
            (isNumber(token) ? qualifiers : words).add(token);
        }
        return new CataloguedWords(words, qualifiers);
    }

    record CataloguedWords(List<String> words, List<String> qualifiers) {
    }

    static boolean isNumber(String token) {
        return Character.isDigit(token.charAt(0));
    }

    private static String normalized(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC);
    }

    private static String withoutApostrophes(String text) {
        return APOSTROPHES.matcher(text).replaceAll("");
    }

    private List<String> tokens(String text) {
        var tokens = new ArrayList<String>();
        var matcher = TOKENS.matcher(fold(text));
        while (matcher.find()) {
            var token = matcher.group();
            if (isNumber(token)) {
                tokens.add(token.replace(',', '.'));
            } else {
                var word = withoutApostrophes(wordFilter.map(filter -> analyzed(token, filter)).orElse(token));
                if (!word.isEmpty()) {
                    tokens.add(word);
                }
            }
        }
        return tokens;
    }

    boolean isStopword(String word) {
        return stopwords.contains(word);
    }

    Set<String> stems(String word) {
        var stems = new LinkedHashSet<String>();
        stemmers.forEach(stemmer -> stems.add(analyzed(word, stemmer)));
        return stems.isEmpty() ? Set.of(word) : stems;
    }

    /** Edge-marked letter trigrams, for fuzzy lookup. */
    static List<String> grams(String word) {
        var marked = "_" + word + "_";
        if (marked.length() <= GRAM_LENGTH) {
            return List.of(marked);
        }
        return IntStream.rangeClosed(0, marked.length() - GRAM_LENGTH)
                .mapToObj(start -> marked.substring(start, start + GRAM_LENGTH))
                .toList();
    }

    /** 1 - edit distance per letter; 0 beyond a typo (one edit, two in long words) or for short words. */
    static double similarity(String first, String second) {
        var longer = Math.max(first.length(), second.length());
        if (Math.min(first.length(), second.length()) < SHORTEST_TYPO_WORD) {
            return 0;
        }
        var distance = editDistance(first, second);
        var typos = longer > LONGEST_WORD_WITH_ONE_TYPO ? 2 : 1;
        return distance > typos ? 0 : 1 - (double) distance / longer;
    }

    /** Damerau-Levenshtein (optimal string alignment) distance. */
    private static int editDistance(String first, String second) {
        var distances = new int[first.length() + 1][second.length() + 1];
        for (var i = 0; i <= first.length(); i++) {
            distances[i][0] = i;
        }
        for (var j = 0; j <= second.length(); j++) {
            distances[0][j] = j;
        }
        for (var i = 1; i <= first.length(); i++) {
            for (var j = 1; j <= second.length(); j++) {
                var substitution = first.charAt(i - 1) == second.charAt(j - 1) ? 0 : 1;
                distances[i][j] = Math.min(Math.min(distances[i - 1][j] + 1, distances[i][j - 1] + 1),
                        distances[i - 1][j - 1] + substitution);
                if (i > 1 && j > 1 && first.charAt(i - 1) == second.charAt(j - 2) && first.charAt(i - 2) == second.charAt(j - 1)) {
                    distances[i][j] = Math.min(distances[i][j], distances[i - 2][j - 2] + 1);
                }
            }
        }
        return distances[first.length()][second.length()];
    }

    /** The word through a single-word analyzer; the word itself if a filter removes it. */
    private static String analyzed(String word, Analyzer analyzer) {
        try (var stream = analyzer.tokenStream("", word)) {
            var term = stream.addAttribute(CharTermAttribute.class);
            stream.reset();
            var result = stream.incrementToken() ? term.toString() : word;
            stream.end();
            return result;
        } catch (IOException impossible) {
            throw new UncheckedIOException("Analysing a string cannot fail to read", impossible);
        }
    }

    private static String fold(String text) {
        var lower = text.toLowerCase(Locale.ROOT).toCharArray();
        var folded = new char[lower.length * 4];
        var length = ASCIIFoldingFilter.foldToASCII(lower, 0, folded, 0, lower.length);
        return new String(folded, 0, length);
    }

    /** Analyses the whole input as one token; thread-safe, as analyzers reuse streams per thread. */
    private static Analyzer singleWordAnalyzer(List<Map<String, String>> filters) {
        try {
            var builder = CustomAnalyzer.builder(LUCENE_RESOURCES).withTokenizer(KeywordTokenizerFactory.NAME);
            for (var filter : filters) {
                var parameters = new HashMap<>(filter);
                builder.addTokenFilter(parameters.remove(FILTER_NAME), parameters);
            }
            return builder.build();
        } catch (IOException exception) {
            throw new UncheckedIOException("A text analysis filter cannot load its words: " + filters, exception);
        }
    }

    private static Set<String> foldedStopwords(Map<String, String> parameters) {
        var factory = new StopFilterFactory(new HashMap<>(parameters));
        try {
            factory.inform(LUCENE_RESOURCES);
        } catch (IOException exception) {
            throw new UncheckedIOException("The stopwords " + parameters + " cannot be read", exception);
        }
        return factory.getStopWords().stream()
                .map(word -> fold(new String((char[]) word)))
                .collect(Collectors.toUnmodifiableSet());
    }
}
