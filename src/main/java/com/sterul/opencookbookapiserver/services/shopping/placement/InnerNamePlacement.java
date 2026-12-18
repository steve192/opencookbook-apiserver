package com.sterul.opencookbookapiserver.services.shopping.placement;

import java.util.Optional;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.NonFoodItems;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;

/**
 * Last: the known names inside a name nothing else places. A non-food name wins ("Trockenshampoo"); otherwise
 * the food matched by those names ("Minutensteak" as "steak"), or the aisle that equally likely foods share
 * ("Hüftsteak"). Places only; it never links, so nutrition is untouched.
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
        var inner = InnerNames.of(query.name(), this::isKnown);
        return inner.parts().stream()
                .map(part -> nonFoodPlacement.place(query.withName(part)))
                .flatMap(Optional::stream)
                .findFirst()
                .or(() -> placeAsFood(query, inner));
    }

    private Optional<ItemPlacement> placeAsFood(PlacementQuery query, InnerNames inner) {
        if (!inner.changed() || inner.parts().isEmpty() || nameRules.ruleBookFor(query.name()).isNotAFood(query.name())) {
            return Optional.empty();
        }
        var named = query.withName(inner.name());
        return matchedFoodPlacement.place(named).or(() -> matchedFoodPlacement.placeTied(named));
    }

    private boolean isKnown(String word) {
        return nonFood.find(word, null).isPresent() || matcher.knowsWord(word);
    }
}
