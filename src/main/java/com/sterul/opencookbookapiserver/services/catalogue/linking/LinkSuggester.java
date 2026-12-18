package com.sterul.opencookbookapiserver.services.catalogue.linking;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.catalogue.matching.ConfidenceBand;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;

/** The most likely food the name rules allow, if confident enough to link. */
@Component
public class LinkSuggester {

    /** Candidates to look at when rules forbid the first ones. */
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

    public Optional<MatchCandidate> suggest(String name, String language, RuleBook rules) {
        if (rules.isNotAFood(name)) {
            return Optional.empty();
        }
        return matcher.rank(name, language, CANDIDATES).stream()
                .filter(candidate -> !rules.forbids(name, candidate.foodKey()))
                .findFirst()
                .filter(candidate -> candidate.band().links());
    }

    /**
     * The foods the name rules allow that are exactly as likely as the best one, when there are several and
     * together they are confident enough to link; none would link alone, as each is the other's rival.
     */
    public List<MatchCandidate> tiedBest(String name, String language, RuleBook rules) {
        if (rules.isNotAFood(name)) {
            return List.of();
        }
        var allowed = matcher.rank(name, language, CANDIDATES).stream()
                .filter(candidate -> !rules.forbids(name, candidate.foodKey()))
                .toList();
        if (allowed.isEmpty()) {
            return List.of();
        }
        var best = allowed.get(0).confidence();
        var tied = allowed.stream().takeWhile(candidate -> candidate.confidence() == best).toList();
        var together = tied.stream().mapToDouble(MatchCandidate::confidence).sum();
        return tied.size() > 1 && ConfidenceBand.of(together).links() ? tied : List.of();
    }
}
