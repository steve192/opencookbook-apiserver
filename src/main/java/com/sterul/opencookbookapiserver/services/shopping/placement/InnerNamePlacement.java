package com.sterul.opencookbookapiserver.services.shopping.placement;

import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.NonFoodItems;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.catalogue.matching.InnerNames;

/**
 * Last: the known names inside a name nothing else places. A non-food name wins ("Trockenshampoo"); otherwise
 * the foods those names most likely mean ("Minutensteak" as "steak"). Places only; it never links, so nutrition
 * is untouched.
 */
@Component
@Order(4)
class InnerNamePlacement implements PlacementSource {

    private final NonFoodItems nonFood;
    private final CatalogueMatcher matcher;
    private final NameRuleService nameRules;
    private final NonFoodPlacement nonFoodPlacement;
    private final MatchedFoodPlacement matchedFoodPlacement;

    InnerNamePlacement(NonFoodItems nonFood, CatalogueMatcher matcher, NameRuleService nameRules,
            NonFoodPlacement nonFoodPlacement, MatchedFoodPlacement matchedFoodPlacement) {
        this.nonFood = nonFood;
        this.matcher = matcher;
        this.nameRules = nameRules;
        this.nonFoodPlacement = nonFoodPlacement;
        this.matchedFoodPlacement = matchedFoodPlacement;
    }

    @Override
    public Optional<ItemPlacement> place(PlacementQuery query) {
        var inner = matcher.innerNames(query.name(), nonFood::isName);
        return inner.parts().stream()
                .map(part -> nonFoodPlacement.place(query.withName(part)))
                .flatMap(Optional::stream)
                .findFirst()
                .or(() -> placeAsFood(query, inner));
    }

    private Optional<ItemPlacement> placeAsFood(PlacementQuery query, InnerNames inner) {
        if (!inner.changed() || inner.parts().isEmpty()) {
            return Optional.empty();
        }
        var rules = nameRules.ruleBookFor(inner.name(), query.name());
        return matchedFoodPlacement.placeLikely(query.withName(inner.name()), rules);
    }
}
