package com.sterul.opencookbookapiserver.services.shopping.placement;

import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.RuleBook;
import com.sterul.opencookbookapiserver.services.catalogue.matching.MatchCandidate;

/** The food a new ingredient of this name would be linked to, for typed names and ingredients without a placed food. */
@Component
@Order(3)
class MatchedFoodPlacement implements PlacementSource {

    private final LinkSuggester suggester;
    private final NameRuleService nameRules;
    private final CatalogueService catalogue;

    MatchedFoodPlacement(LinkSuggester suggester, NameRuleService nameRules, CatalogueService catalogue) {
        this.suggester = suggester;
        this.nameRules = nameRules;
        this.catalogue = catalogue;
    }

    @Override
    public Optional<ItemPlacement> place(PlacementQuery query) {
        return suggester.suggest(query.name(), query.language(), nameRules.ruleBookFor(query.name()))
                .flatMap(candidate -> catalogue.findFood(candidate.foodKey()))
                .flatMap(ItemPlacement::of);
    }

    /** Where the foods the name most likely means are sold, when they agree; their icon only if they share it. */
    Optional<ItemPlacement> placeLikely(PlacementQuery query, RuleBook rules) {
        var keys = suggester.likelyFoods(query.name(), query.language(), rules).stream()
                .map(MatchCandidate::foodKey)
                .toList();
        if (keys.isEmpty()) {
            return Optional.empty();
        }
        var placements = catalogue.findFoods(keys).stream().flatMap(food -> ItemPlacement.of(food).stream()).toList();
        var aisles = placements.stream().map(ItemPlacement::aisle).distinct().toList();
        if (placements.size() < keys.size() || aisles.size() != 1) {
            return Optional.empty();
        }
        var icons = placements.stream().map(ItemPlacement::icon).distinct().toList();
        return Optional.of(new ItemPlacement(aisles.get(0), icons.size() == 1 ? icons.get(0) : null));
    }
}
