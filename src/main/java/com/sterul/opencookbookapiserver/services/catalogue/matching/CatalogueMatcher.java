package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

import lombok.extern.slf4j.Slf4j;

/** Matches typed ingredient names to catalogue foods with a calibrated confidence. The index is swapped atomically. */
@Component
@Slf4j
public class CatalogueMatcher {

    /** Bump on every change to matching logic or weights; stored with automatic links. */
    public static final int VERSION = 4;

    /** Per language. */
    private static final int CANDIDATE_NAMES = 30;
    /** Best first; the account's language decides only between equals. */
    private static final Comparator<Scored> RANKING = Comparator.comparingDouble(Scored::logOdds).reversed()
            .thenComparing(Scored::preferred, Comparator.reverseOrder());

    private final CatalogueDataset.Lexicons lexicons;
    private final List<String> languages;
    /** States that say a food is as it comes ("roh"), which asking for or leaving out changes nothing. */
    private final Set<String> unpreparedStates;
    private final MatcherWeights weights;
    private final AtomicReference<CatalogueIndex> index = new AtomicReference<>();

    @Autowired
    public CatalogueMatcher(CatalogueDatasetReader reader) {
        this(reader, MatcherWeights.shipped(reader));
    }

    /** For calibration with other weights. */
    public CatalogueMatcher(CatalogueDatasetReader reader, MatcherWeights weights) {
        this.lexicons = reader.lexicons();
        this.languages = reader.manifest().languages();
        this.unpreparedStates = reader.states().states().stream()
                .filter(CatalogueDataset.State::unprepared)
                .map(CatalogueDataset.State::key)
                .collect(Collectors.toUnmodifiableSet());
        this.weights = weights;
    }

    public void rebuild(Collection<MatchableFood> foods) {
        var started = System.nanoTime();
        index.set(CatalogueIndex.build(foods, lexicons, languages));
        log.info("Catalogue matcher index built over {} foods in {} ms", foods.size(), (System.nanoTime() - started) / 1_000_000);
    }

    public boolean isReady() {
        return index.get() != null;
    }

    public void requireReady() {
        if (!isReady()) {
            throw new ApiException(ApiErrorCode.CONFLICT, "The matcher is not ready: the catalogue is still being imported");
        }
    }

    /**
     * The names inside the name the catalogue knows (a word or a stem, in any language) or {@code alsoKnown} accepts;
     * only the latter while not ready.
     */
    public InnerNames innerNames(String name, Predicate<String> alsoKnown) {
        var current = index.get();
        return InnerNames.of(name, word -> alsoKnown.test(word) || current != null && current.knows(word));
    }

    /**
     * @param language the account's language, preferred where the text fits several equally; null if unknown
     */
    public Optional<MatchCandidate> match(String typedName, String language) {
        return rank(typedName, language, 1).stream().filter(candidate -> candidate.band().links()).findFirst();
    }

    /**
     * Most likely first; empty while not ready. The languages the text reads best in find their candidates; they
     * compete in one ranking, keeping the best name per food.
     */
    public List<MatchCandidate> rank(String typedName, String language, int limit) {
        var current = index.get();
        if (current == null || typedName == null) {
            return List.of();
        }
        var byFood = new LinkedHashMap<String, Scored>();
        var fits = new LinkedHashMap<LanguageIndex, Double>();
        current.languages().forEach(languageIndex -> fits.put(languageIndex, languageIndex.analyzer().knownShare(typedName)));
        var bestFit = Collections.max(fits.values());
        // A word belongs to the languages the text reads best in: "Puten Steak" is no French steak, "grüne" no
        // misspelt "prune", and the "steak" of "Hüftsteak" does not count against "Rind Hüfte".
        var reading = current.languages().stream().filter(languageIndex -> fits.get(languageIndex).equals(bestFit)).toList();
        Predicate<String> foodWord = word -> reading.stream().anyMatch(languageIndex -> languageIndex.analyzer().namesFood(word));
        for (var languageIndex : reading) {
            var typed = languageIndex.analyzer().typed(typedName, foodWord);
            if (typed.namesNothing()) {
                continue;
            }
            var preferred = languageIndex.language().equals(language);
            languageIndex.search(typed, CANDIDATE_NAMES).stream()
                    .map(entry -> score(typed, preferred, entry, current))
                    // A name explaining none of the typed words only shares letters with them.
                    .filter(scored -> scored.features().queryCoverage() > 0)
                    .forEach(scored -> byFood.merge(scored.food().key(), scored,
                            (first, second) -> RANKING.compare(first, second) <= 0 ? first : second));
        }
        var ranked = byFood.values().stream().sorted(RANKING).toList();
        return withMargins(ranked).stream().limit(limit).toList();
    }

    private Scored score(AnalyzedName typed, boolean preferred, LanguageIndex.Entry entry, CatalogueIndex current) {
        var food = stateFitting(typed.states(), entry.food(), current);
        var comparison = NameComparison.compare(typed, entry.name());
        var wanted = withoutUnprepared(typed.states());
        // A name that leaves a state of its food unsaid means the food with it: "raisins" are dried. Only all of it:
        // "currypaste" is no curry powder.
        var implied = comparison.queryCoverage() == 1 ? unsaid(entry) : Set.<String>of();
        var has = withoutUnprepared(food.states()).stream().filter(state -> !implied.contains(state))
                .collect(Collectors.toSet());
        var features = new MatchFeatures(
                comparison.queryCoverage(),
                comparison.candidateCoverage(),
                comparison.exact() ? 1 : 0,
                comparison.fuzzyShare(),
                comparison.unexplainedWords(),
                comparison.conflictingFoodWords(),
                comparison.otherFoodWords(),
                difference(wanted, has),
                difference(has, wanted),
                0);
        return new Scored(food, features, weights.logOddsWithoutMargin(features), preferred);
    }

    /** The base or variant whose states fit best; the base on a tie. */
    private MatchableFood stateFitting(Set<String> typedStates, MatchableFood base, CatalogueIndex current) {
        var wanted = withoutUnprepared(typedStates);
        var options = new ArrayList<MatchableFood>();
        options.add(base);
        options.addAll(current.variantsOf(base));
        return options.stream()
                .min(Comparator.comparingInt((MatchableFood option) -> {
                    var has = withoutUnprepared(option.states());
                    // A missing state changes the food more than an unasked one.
                    return 2 * difference(wanted, has) + difference(has, wanted);
                }))
                .orElse(base);
    }

    private List<MatchCandidate> withMargins(List<Scored> ranked) {
        var candidates = new ArrayList<MatchCandidate>();
        for (var position = 0; position < ranked.size(); position++) {
            var scored = ranked.get(position);
            var margin = MatcherWeights.logistic(scored.logOdds()) - rivalProbability(ranked, position);
            var features = scored.features().withMargin(margin);
            candidates.add(new MatchCandidate(scored.food().key(), weights.confidence(features), features));
        }
        return candidates;
    }

    /** The runner-up's for the best candidate, the best's for every other; 0 without a rival. */
    private static double rivalProbability(List<Scored> ranked, int position) {
        var rival = position == 0 ? 1 : 0;
        return rival < ranked.size() ? MatcherWeights.logistic(ranked.get(rival).logOdds()) : 0;
    }

    private static Set<String> unsaid(LanguageIndex.Entry entry) {
        return entry.food().states().stream()
                .filter(state -> !entry.name().states().contains(state))
                .collect(Collectors.toSet());
    }

    private Set<String> withoutUnprepared(Set<String> states) {
        return states.stream().filter(state -> !unpreparedStates.contains(state)).collect(Collectors.toSet());
    }

    private static int difference(Set<String> from, Set<String> without) {
        return (int) from.stream().filter(state -> !without.contains(state)).count();
    }

    /** @param preferred whether the name is in the account's language */
    private record Scored(MatchableFood food, MatchFeatures features, double logOdds, boolean preferred) {
    }
}
