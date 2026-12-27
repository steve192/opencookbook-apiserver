package com.sterul.opencookbookapiserver.entities.recipe;

import java.util.function.Predicate;

/** What a {@link CollectionRule} can ask of a recipe. */
public enum CollectionFilter {
    TIME(rule -> rule.maxMinutes() != null),
    MEAL(rule -> !rule.mealTypes().isEmpty()),
    DIET(rule -> rule.diet() != null),
    INGREDIENTS(rule -> !rule.ingredients().isEmpty()),
    FAVOURITES(CollectionRule::favourite),
    LONG_NOT_COOKED(CollectionRule::longNotCooked),
    CALORIES(rule -> rule.maxCalories() != null),
    MACRO_STYLE(rule -> rule.macroStyle() != null && rule.macroStyle() != MacroStyle.BALANCED),
    COLLECTIONS(rule -> !rule.collectionIds().isEmpty());

    private final Predicate<CollectionRule> usedBy;

    CollectionFilter(Predicate<CollectionRule> usedBy) {
        this.usedBy = usedBy;
    }

    boolean isUsedBy(CollectionRule rule) {
        return usedBy.test(rule);
    }
}
