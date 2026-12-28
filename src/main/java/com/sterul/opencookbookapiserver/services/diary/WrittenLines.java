package com.sterul.opencookbookapiserver.services.diary;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.DishIngredient;

/**
 * Which line of the recipe each ingredient of a dish stands for. A recipe's lines are new ones after every change, so
 * they are found by their ingredient, the first with the first where it has several lines.
 */
final class WrittenLines {

    private final List<IngredientNeed> needs;
    private final Map<DishIngredient, Integer> indexes = new IdentityHashMap<>();

    private WrittenLines(List<IngredientNeed> needs) {
        this.needs = needs;
    }

    static WrittenLines of(CookedDish dish) {
        var written = new WrittenLines(dish.getRecipe() == null ? List.of() : dish.getRecipe().getNeededIngredients());
        var waiting = new HashMap<Long, Deque<Integer>>();
        for (var index = 0; index < written.needs.size(); index++) {
            waiting.computeIfAbsent(written.needs.get(index).getIngredient().getId(), id -> new ArrayDeque<>()).add(index);
        }
        for (var line : dish.getIngredients()) {
            var index = line.getRecipeIngredient() == null ? null
                    : waiting.getOrDefault(line.getRecipeIngredient().getId(), new ArrayDeque<>()).poll();
            if (index != null) {
                written.indexes.put(line, index);
            }
        }
        return written;
    }

    /** Its place in the recipe; null for an added ingredient, and for one the recipe has no longer. */
    Integer indexOf(DishIngredient line) {
        return indexes.get(line);
    }

    /** Null like its index. */
    IngredientNeed needOf(DishIngredient line) {
        var index = indexOf(line);
        return index == null ? null : needs.get(index);
    }
}
