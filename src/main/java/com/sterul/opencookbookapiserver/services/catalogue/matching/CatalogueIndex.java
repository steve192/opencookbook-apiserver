package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;

/** Immutable index over catalogue names, one {@link LanguageIndex} per catalogue language. */
final class CatalogueIndex {

    private final List<LanguageIndex> languages;
    private final Map<String, List<MatchableFood>> variantsByBase;

    private CatalogueIndex(List<LanguageIndex> languages, Collection<MatchableFood> foods) {
        this.languages = List.copyOf(languages);
        this.variantsByBase = foods.stream().filter(food -> food.variantOf() != null)
                .collect(Collectors.groupingBy(MatchableFood::variantOf));
    }

    static CatalogueIndex build(Collection<MatchableFood> foods, CatalogueDataset.Lexicons lexicons, List<String> languages) {
        var vocabularies = languages.stream()
                .collect(Collectors.toMap(Function.identity(), language -> Vocabulary.of(language, foods, lexiconOf(lexicons, language))));
        Predicate<String> foodWord = word -> vocabularies.values().stream().anyMatch(vocabulary -> vocabulary.namesFood(word));
        return new CatalogueIndex(languages.stream()
                .map(vocabularies::get)
                .map(vocabulary -> LanguageIndex.build(vocabulary, loans(vocabulary, vocabularies), foodWord, foods))
                .toList(), foods);
    }

    List<LanguageIndex> languages() {
        return languages;
    }

    /** Whether any language knows the single word. */
    boolean knows(String word) {
        return languages.stream().anyMatch(language -> language.analyzer().knows(word));
    }

    List<MatchableFood> variantsOf(MatchableFood base) {
        return variantsByBase.getOrDefault(base.key(), List.of());
    }

    /** The catalogue's vocabularies of the languages this one borrows words from. */
    private static List<Vocabulary> loans(Vocabulary vocabulary, Map<String, Vocabulary> vocabularies) {
        return vocabulary.analysis().loanwordsFrom().stream().map(vocabularies::get).filter(Objects::nonNull).toList();
    }

    private static CatalogueDataset.Lexicon lexiconOf(CatalogueDataset.Lexicons lexicons, String language) {
        return lexicons.lexicons().stream()
                .filter(lexicon -> lexicon.language().equals(language))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("The catalogue language " + language + " has no lexicon"));
    }
}
