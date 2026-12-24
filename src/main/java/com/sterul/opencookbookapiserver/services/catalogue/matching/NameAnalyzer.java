package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Splits names of one language into naming words and states; stopwords are dropped. Typed and catalogue names differ:
 * - typed names drop units ("Knoblauchzehen") unless they are all there is ("cloves"); unit or state compound
 *   parts need no explaining unless the whole word is a catalogue word ("Glasnudeln");
 * - catalogue compounds may have an unknown part ("Speise-zwiebel"), typed words may not ("mehligkochend");
 * - numbers are words when typed, but qualifiers in catalogue names, like bracketed words.
 */
final class NameAnalyzer {

    private final TextAnalysis analysis;
    private final LexiconWords lexicon;
    private final Vocabulary vocabulary;
    private final Predicate<String> foodWordAnywhere;
    private final CompoundSplitter splitter;

    /**
     * @param loans            vocabularies of the languages this one borrows words from ("Burgerbrötchen"): their words may be
     *                         compound parts, but only the language's own words say that a text is in it
     * @param foodWordAnywhere whether a catalogue word alone names a food in any language: a candidate leaving it
     *                         unexplained names more than was typed
     */
    NameAnalyzer(Vocabulary vocabulary, List<Vocabulary> loans, Predicate<String> foodWordAnywhere) {
        this.analysis = vocabulary.analysis();
        this.lexicon = vocabulary.lexicon();
        this.vocabulary = vocabulary;
        this.foodWordAnywhere = foodWordAnywhere;
        var dictionary = new HashSet<>(vocabulary.words());
        var shortParts = new HashSet<>(vocabulary.shortFoodWords());
        loans.forEach(loan -> {
            dictionary.addAll(loan.words());
            shortParts.addAll(loan.shortFoodWords());
        });
        this.splitter = new CompoundSplitter(dictionary, shortParts);
    }

    /** @param foodWord whether a typed word alone names a food in a language the text is read in */
    AnalyzedName typed(String name, Predicate<String> foodWord) {
        var words = new ArrayList<AnalyzedWord>();
        var unitWords = new ArrayList<String>();
        var states = new HashSet<String>();
        for (var word : analysis.typedWords(name)) {
            if (TextAnalysis.isNumber(word)) {
                words.add(new AnalyzedWord(word, Set.of(word), List.of(), false));
            } else if (!analysis.isStopword(word)) {
                var state = lexicon.state(word);
                if (state.isPresent()) {
                    states.add(state.get());
                } else if (lexicon.isUnit(word)) {
                    unitWords.add(word);
                } else {
                    words.add(typedWord(word, states, foodWord));
                }
            }
        }
        if (words.isEmpty()) {
            unitWords.forEach(word -> words.add(typedWord(word, states, foodWord)));
        }
        return new AnalyzedName(words, List.of(), states);
    }

    /** Whether the word alone names a food in this language. */
    boolean namesFood(String word) {
        return vocabulary.namesFood(word);
    }

    /** Whether a single typed word, or one of its stems, is a catalogue or lexicon word of this language. */
    boolean knows(String word) {
        var words = analysis.typedWords(word);
        return words.size() == 1 && knowsTypedWord(words.get(0));
    }

    /**
     * How well the name reads in this language: the share of its words that are catalogue, lexicon or stop words
     * or compounds of them; 0 without words.
     */
    double knownShare(String name) {
        var words = analysis.typedWords(name).stream().filter(word -> !TextAnalysis.isNumber(word)).toList();
        var known = words.stream()
                .filter(word -> analysis.isStopword(word) || lexicon.state(word).isPresent()
                        || lexicon.isDescription(word) || knowsTypedWord(word) || isOwnCompound(word))
                .count();
        return words.isEmpty() ? 0 : (double) known / words.size();
    }

    /** "Burgerbrötchen", but not "Cheeseburger": a compound of loanwords only says nothing about the language. */
    private boolean isOwnCompound(String word) {
        return splitter.split(word).filter(parts -> parts.stream().anyMatch(this::knowsTypedWord)).isPresent();
    }

    private boolean knowsTypedWord(String word) {
        return vocabulary.words().contains(word) || analysis.stems(word).stream().anyMatch(vocabulary.words()::contains);
    }

    AnalyzedName catalogued(String name) {
        var cataloguedWords = analysis.cataloguedWords(name);
        var words = new ArrayList<AnalyzedWord>();
        var states = new HashSet<String>();
        for (var word : cataloguedWords.words()) {
            if (analysis.isStopword(word)) {
                continue;
            }
            var state = lexicon.state(word);
            if (state.isPresent()) {
                states.add(state.get());
            } else {
                words.add(cataloguedWord(word));
            }
        }
        var qualifiers = cataloguedWords.qualifiers().stream()
                .filter(word -> TextAnalysis.isNumber(word) || !analysis.isStopword(word))
                .map(word -> new AnalyzedWord(word, TextAnalysis.isNumber(word) ? Set.of(word) : analysis.stems(word), List.of(), false))
                .toList();
        return new AnalyzedName(words, qualifiers, states);
    }

    /** State parts of a compound add to {@code states}. */
    private AnalyzedWord typedWord(String word, Set<String> states, Predicate<String> foodWord) {
        var parts = splitter.split(word).stream().flatMap(List::stream)
                .map(part -> typedPart(part, splitter.isKnown(word), states, foodWord))
                .toList();
        return new AnalyzedWord(word, analysis.stems(word), parts, foodWord.test(word), lexicon.isDescription(word));
    }

    private AnalyzedWord cataloguedWord(String word) {
        var stems = analysis.stems(word);
        var parts = splitter.splitNamingPart(word).stream().flatMap(List::stream)
                .map(part -> namePart(part, analysis.stems(part), foodWordAnywhere.test(part)))
                .toList();
        return new AnalyzedWord(word, stems, parts, foodWordAnywhere.test(word));
    }

    private AnalyzedWord.Part typedPart(String text, boolean wordIsKnown, Set<String> states, Predicate<String> foodWord) {
        var stems = analysis.stems(text);
        if (!wordIsKnown) {
            var state = lexicon.state(text);
            if (state.isPresent()) {
                states.add(state.get());
                return new AnalyzedWord.Part(text, stems, AnalyzedWord.Kind.STATE, false);
            }
            if (lexicon.isUnit(text)) {
                return new AnalyzedWord.Part(text, stems, AnalyzedWord.Kind.UNIT, false);
            }
        }
        return namePart(text, stems, foodWord.test(text));
    }

    private static AnalyzedWord.Part namePart(String text, Set<String> stems, boolean foodWord) {
        return new AnalyzedWord.Part(text, stems, AnalyzedWord.Kind.NAME, foodWord);
    }
}
