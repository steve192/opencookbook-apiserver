package com.sterul.opencookbookapiserver.services.catalogue.linking;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.catalogue.matching.ConfidenceBand;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;

/** The foods a name most likely means among those the name rules allow. */
@Component
public class LinkSuggester {

    /** Candidates to look at when rules forbid the first ones, and the most foods a tie is told apart from. */
    private static final int CANDIDATES = 5;

    private final CatalogueMatcher matcher;

    public LinkSuggester(CatalogueMatcher matcher) {
        this.matcher = matcher;
    }

    public boolean isReady() {
        return matcher.isReady();
    }

    public void requireReady() {
        matcher.requireReady();
    }

    /** The most likely food, if confident enough to link. */
    public Optional<MatchCandidate> suggest(String name, String language, RuleBook rules) {
        return allowed(ranked(name, language, rules), name, rules).stream().findFirst()
                .filter(candidate -> candidate.band().links());
    }

    /**
     * The food {@link #suggest} links, or else the foods exactly as likely as the best when there are several and
     * together they are confident enough to link; empty when the tie may go on past the candidates looked at.
     */
    public List<MatchCandidate> likelyFoods(String name, String language, RuleBook rules) {
        var ranked = ranked(name, language, rules);
        var allowed = allowed(ranked, name, rules);
        if (allowed.isEmpty() || allowed.get(0).band().links()) {
            return allowed.stream().limit(1).toList();
        }
        var best = allowed.get(0).confidence();
        var tied = allowed.stream().takeWhile(candidate -> candidate.confidence() == best).toList();
        var together = tied.stream().mapToDouble(MatchCandidate::confidence).sum();
        var mayGoOn = ranked.size() == CANDIDATES && ranked.getLast().confidence() == best;
        return tied.size() > 1 && !mayGoOn && ConfidenceBand.of(together).links() ? tied : List.of();
    }

    private List<MatchCandidate> ranked(String name, String language, RuleBook rules) {
        return rules.isNotAFood(name) ? List.of() : matcher.rank(name, language, CANDIDATES);
    }

    private static List<MatchCandidate> allowed(List<MatchCandidate> ranked, String name, RuleBook rules) {
        return ranked.stream().filter(candidate -> !rules.forbids(name, candidate.foodKey())).toList();
    }
}
