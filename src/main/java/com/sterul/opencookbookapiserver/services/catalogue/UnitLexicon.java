package com.sterul.opencookbookapiserver.services.catalogue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

/** Units and their words in all shipped languages ("EL", "tbsp"). */
@Component
public class UnitLexicon {

    private static final String PIECE = "piece";

    private final Map<String, CatalogueDataset.Unit> unitsByKey;
    private final Map<String, CatalogueDataset.Unit> unitsByWord;
    /** Per language, the word it writes each unit with, by unit key. */
    private final Map<String, Map<String, String>> firstWords;
    /** Per language, the words to choose a unit from. */
    private final Map<String, List<String>> choices;
    private final List<CountUnit> countUnits;
    private final int longestUnitWords;

    /** @param words in every language */
    public record CountUnit(CatalogueDataset.Unit unit, List<String> words) {
    }

    public UnitLexicon(CatalogueDatasetReader reader) {
        unitsByKey = reader.units().units().stream()
                .collect(Collectors.toUnmodifiableMap(CatalogueDataset.Unit::key, Function.identity()));
        var byWord = new HashMap<String, CatalogueDataset.Unit>();
        for (var lexicon : reader.lexicons().lexicons()) {
            lexicon.units().forEach((key, words) -> words.forEach(word -> byWord.put(IngredientNames.normalise(word), unitsByKey.get(key))));
        }
        unitsByWord = Map.copyOf(byWord);
        countUnits = reader.units().units().stream().filter(unit -> unit.kind() == CatalogueDataset.UnitKind.COUNT)
                .map(unit -> new CountUnit(unit, reader.lexicons().lexicons().stream()
                        .flatMap(lexicon -> lexicon.units().getOrDefault(unit.key(), List.of()).stream()).distinct().toList()))
                .toList();
        longestUnitWords = unitsByWord.keySet().stream().mapToInt(word -> word.split(" ").length).max().orElse(1);
        firstWords = reader.lexicons().lexicons().stream().collect(Collectors.toUnmodifiableMap(
                CatalogueDataset.Lexicon::language,
                lexicon -> lexicon.units().entrySet().stream()
                        .filter(entry -> !entry.getValue().isEmpty())
                        .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                                entry -> entry.getValue().getFirst()))));
        choices = reader.lexicons().lexicons().stream().collect(Collectors.toUnmodifiableMap(
                CatalogueDataset.Lexicon::language,
                lexicon -> choicesOf(firstWords.get(lexicon.language()), lexicon.commonUnits())));
    }

    private static List<String> choicesOf(Map<String, String> wordsByUnit, List<String> commonUnits) {
        var others = wordsByUnit.entrySet().stream()
                .filter(entry -> !commonUnits.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .sorted(String.CASE_INSENSITIVE_ORDER);
        return Stream.concat(commonUnits.stream().map(wordsByUnit::get), others).toList();
    }

    /** The first word of every unit in the language, the common ones first, the others by name; none for a language without a lexicon. */
    public List<String> wordsIn(String language) {
        return choices.getOrDefault(language, List.of());
    }

    /** Units like a slice or a can, whose weight depends on the food. */
    public List<CountUnit> countUnits() {
        return countUnits;
    }

    /** The unit as the language writes it: "EL" is "c. à soupe" in French; unchanged where either is unknown. */
    public String inLanguage(String word, String language) {
        if (language == null) {
            return word;
        }
        return resolve(word).map(unit -> firstWords.getOrDefault(language, Map.of()).get(unit.key())).orElse(word);
    }

    public Optional<CatalogueDataset.Unit> resolve(String word) {
        return word == null ? Optional.empty() : Optional.ofNullable(unitsByWord.get(IngredientNames.normalise(word)));
    }

    /** A line without a unit counts pieces ("2 Eier"). */
    public Optional<CatalogueDataset.Unit> resolveLineUnit(String word) {
        return word == null || word.isBlank() ? unit(PIECE) : resolve(word);
    }

    public boolean isKnownUnit(String word) {
        return resolve(word).isPresent();
    }

    /** Every unit word, normalised. */
    public Set<String> words() {
        return unitsByWord.keySet();
    }

    /** How many words the longest unit has: "c. à soupe rase" four. */
    public int longestUnitWords() {
        return longestUnitWords;
    }

    public Optional<CatalogueDataset.Unit> unit(String key) {
        return Optional.ofNullable(unitsByKey.get(key));
    }
}
