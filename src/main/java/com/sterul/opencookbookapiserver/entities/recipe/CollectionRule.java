package com.sterul.opencookbookapiserver.entities.recipe;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertFalse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * What fills a collection by itself; a recipe has to meet all of it. The app works out which recipes do, from the
 * cookbook it holds anyway. Stored as JSON.
 *
 * @param maxMinutes         null for any time
 * @param mealTypes          a recipe has to be marked for one of them; empty for any meal
 * @param diet               null for any diet
 * @param ingredients        words a recipe's ingredients have to contain
 * @param favourite          only the reader's favourites
 * @param longNotCooked      only what was not cooked for a long time, or never
 * @param maxCalories        per serving, in kcal; null for any
 * @param macroStyle         null for any
 * @param collectionIds      collections filled by hand
 * @param inEveryCollection  whether a recipe has to be in all of them, or in any
 */
public record CollectionRule(
        @Positive Integer maxMinutes,
        Set<MealType> mealTypes,
        Diet diet,
        @Size(max = 20) List<@NotBlank @Size(max = 100) String> ingredients,
        boolean favourite,
        boolean longNotCooked,
        @Positive Integer maxCalories,
        MacroStyle macroStyle,
        @Size(max = 100) Set<Long> collectionIds,
        boolean inEveryCollection) {

    public CollectionRule {
        mealTypes = mealTypes == null ? Set.of() : Set.copyOf(mealTypes);
        ingredients = ingredients == null ? List.of() : List.copyOf(ingredients);
        // Balanced asks for nothing.
        macroStyle = macroStyle == MacroStyle.BALANCED ? null : macroStyle;
        collectionIds = collectionIds == null ? Set.of() : Set.copyOf(collectionIds);
    }

    public List<CollectionFilter> filters() {
        return Arrays.stream(CollectionFilter.values()).filter(filter -> filter.isUsedBy(this)).toList();
    }

    @JsonIgnore
    @AssertFalse
    public boolean isEmpty() {
        return filters().isEmpty();
    }

    public CollectionRule withoutCollection(Long id) {
        var others = new HashSet<>(collectionIds);
        others.remove(id);
        return new CollectionRule(maxMinutes, mealTypes, diet, ingredients, favourite, longNotCooked, maxCalories,
                macroStyle, others, inEveryCollection);
    }
}
