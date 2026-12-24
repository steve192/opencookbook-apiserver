package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;

/**
 * A language's own words: its text analysis, its lexicon words and the words of its catalogue names.
 *
 * @param words          the lexicon's unit and state words, and the catalogue's words with their stems
 * @param foodWordStems  stems of single-word names: such a word alone names a food
 * @param shortFoodWords single-word names too short to be compound parts anywhere but at the edges ("öl")
 */
record Vocabulary(TextAnalysis analysis, LexiconWords lexicon, Set<String> words, Set<String> foodWordStems,
        Set<String> shortFoodWords) {

    Vocabulary {
        words = Set.copyOf(words);
        foodWordStems = Set.copyOf(foodWordStems);
        shortFoodWords = Set.copyOf(shortFoodWords);
    }

    static Vocabulary of(String language, Collection<MatchableFood> foods, CatalogueDataset.Lexicon lexicon) {
        var analysis = TextAnalysis.of(language);
        var lexiconWords = new LexiconWords(lexicon, analysis);
        var words = new HashSet<>(lexiconWords.words());
        var foodWordStems = new HashSet<String>();
        var shortFoodWords = new HashSet<String>();
        namesIn(language, foods).forEach(name -> {
            var nameWords = analysis.cataloguedWords(name).words().stream()
                    .filter(word -> !analysis.isStopword(word) && lexiconWords.state(word).isEmpty())
                    .toList();
            for (var word : nameWords) {
                words.add(word);
                words.addAll(analysis.stems(word));
            }
            if (nameWords.size() == 1) {
                foodWordStems.addAll(analysis.stems(nameWords.get(0)));
                if (nameWords.get(0).length() < CompoundSplitter.SHORTEST_PART) {
                    shortFoodWords.add(nameWords.get(0));
                }
            }
        });
        return new Vocabulary(analysis, lexiconWords, words, foodWordStems, shortFoodWords);
    }

    String language() {
        return analysis.language();
    }

    /** Whether the word, stemmed in this language, alone names a food in it. */
    boolean namesFood(String word) {
        return analysis.stems(word).stream().anyMatch(foodWordStems::contains);
    }

    private static Stream<String> namesIn(String language, Collection<MatchableFood> foods) {
        return foods.stream().flatMap(food -> food.names().stream())
                .filter(name -> name.language().equals(language))
                .map(MatchableFood.Name::name);
    }
}
