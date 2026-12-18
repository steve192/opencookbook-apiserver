package com.sterul.opencookbookapiserver.services.shopping.placement;

import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.CatalogueService;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;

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

    /** Where equally likely foods are all sold, when they agree on the aisle; their icon only if they share it. */
    Optional<ItemPlacement> placeTied(PlacementQuery query) {
        var tied = suggester.tiedBest(query.name(), query.language(), nameRules.ruleBookFor(query.name()));
        var placements = tied.stream()
                .flatMap(candidate -> catalogue.findFood(candidate.foodKey()).flatMap(ItemPlacement::of).stream())
                .toList();
        var aisles = placements.stream().map(ItemPlacement::aisle).distinct().toList();
        if (tied.isEmpty() || placements.size() < tied.size() || aisles.size() != 1) {
            return Optional.empty();
        }
        var icons = placements.stream().map(ItemPlacement::icon).distinct().toList();
        return Optional.of(new ItemPlacement(aisles.get(0), icons.size() == 1 ? icons.get(0) : null));
    }
}
