package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

/**
 * Whether two names mean the same product, though one says more ("Whole milk", "Whole milk 3.5 % 1 l"). Read in every
 * language of the catalogue, as people of one instance needn't share one.
 */
@Component
public class ProductNames {

    /** Of the words of the shorter name, in the longer one. */
    private static final double SHARE_IN_COMMON = 0.5;

    private final List<TextAnalysis> analyses;

    public ProductNames(CatalogueDatasetReader dataset) {
        this.analyses = dataset.manifest().languages().stream().map(TextAnalysis::of).toList();
    }

    public boolean alike(String one, String other) {
        return analyses.stream().anyMatch(analysis -> alike(words(one, analysis), words(other, analysis), analysis));
    }

    /** Whether two people mean the same brand, spelled or typed a little differently ("Dr. Oetker", "dr oetker"). */
    public boolean sameBrand(String one, String other) {
        return one.equals(other) || analyses.stream().anyMatch(analysis -> {
            var letters = String.join("", analysis.typedWords(one));
            var otherLetters = String.join("", analysis.typedWords(other));
            return !letters.isEmpty() && letters.equals(otherLetters) || TextAnalysis.similarity(letters, otherLetters) > 0;
        });
    }

    private static boolean alike(List<String> one, List<String> other, TextAnalysis analysis) {
        var shorter = one.size() <= other.size() ? one : other;
        var longer = shorter == one ? other : one;
        var common = shorter.stream().filter(word -> longer.stream().anyMatch(match -> sameWord(word, match, analysis))).count();
        return common > 0 && common >= SHARE_IN_COMMON * shorter.size();
    }

    private static boolean sameWord(String one, String other, TextAnalysis analysis) {
        return !Collections.disjoint(analysis.stems(one), analysis.stems(other)) || TextAnalysis.similarity(one, other) > 0;
    }

    /** Numbers say how much is in the package, not what. */
    private static List<String> words(String name, TextAnalysis analysis) {
        return analysis.typedWords(name).stream()
                .filter(word -> !TextAnalysis.isNumber(word) && !analysis.isStopword(word)).toList();
    }
}
