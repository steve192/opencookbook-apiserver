package com.sterul.opencookbookapiserver.services.shopping.history;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.services.catalogue.NonFoodItems;
import com.sterul.opencookbookapiserver.services.catalogue.linking.LinkSuggester;
import com.sterul.opencookbookapiserver.services.catalogue.linking.NameRuleService;
import com.sterul.opencookbookapiserver.services.catalogue.matching.ConfidenceBand;

/**
 * What an item name buys: "Knoblauch" and "Knoblauchzehen" are one product. The language of whoever typed it plays
 * no part, so a name is the same product for everybody.
 */
@Component
public class ProductKeys {

    private final NonFoodItems nonFood;
    private final LinkSuggester foods;
    private final NameRuleService nameRules;

    public ProductKeys(NonFoodItems nonFood, LinkSuggester foods, NameRuleService nameRules) {
        this.nonFood = nonFood;
        this.foods = foods;
        this.nameRules = nameRules;
    }

    /** Whether foods can be told by their names yet. */
    public boolean areReady() {
        return foods.isReady();
    }

    /** The name itself when the catalogue does not know it for certain: "Milka Vollmilch" is no milk. */
    public String of(String nameKey) {
        return nonFood.find(nameKey, null).map(item -> "item:" + item.key())
                .or(() -> foodCalled(nameKey))
                .orElse(nameKey);
    }

    private Optional<String> foodCalled(String nameKey) {
        return foods.suggest(nameKey, null, nameRules.ruleBookFor(nameKey))
                .filter(food -> food.band() == ConfidenceBand.SILENT)
                .map(food -> "food:" + food.foodKey());
    }
}
