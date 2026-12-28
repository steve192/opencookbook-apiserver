package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.math.Medians;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutrientAmounts;

/** Splits a recipe's ingredients into the pots it was cooked in, and says how much each holds and weighs. */
@Component
class DishPots {

    /** What "like last time" looks back on. */
    private static final int WEIGHINGS_COMPARED = 3;

    private final CookedWeights cookedWeights;

    DishPots(CookedWeights cookedWeights) {
        this.cookedWeights = cookedWeights;
    }

    /**
     * @param stored  the dish as somebody weighed it; null while nobody did
     * @param earlier dishes of the recipe, the latest first
     */
    List<DishView.Pot> of(List<Set<Long>> division, List<LineNutrition> lines, double timesTheRecipe, int servings,
            CookedDish stored, List<CookedDish> earlier) {
        return IntStream.range(0, division.size())
                .mapToObj(index -> pot(index, division, lines, timesTheRecipe, servings, stored, earlier))
                .toList();
    }

    private DishView.Pot pot(int index, List<Set<Long>> division, List<LineNutrition> lines, double timesTheRecipe,
            int servings, CookedDish stored, List<CookedDish> earlier) {
        var own = lines.stream().filter(line -> potOf(line, division) == index).toList();
        var nutrients = own.stream().map(LineNutrition::values)
                .reduce(NutrientAmounts.NONE, NutrientAmounts::plus).dividedBy(1 / timesTheRecipe);
        var ingredients = own.stream().map(line -> line.need().getIngredient()).distinct().toList();
        var weighed = stored == null ? null : stored.getParts().get(index).getGrams();
        if (weighed != null) {
            return new DishView.Pot(ingredients, nutrients, weighed.doubleValue(), WeightSource.WEIGHED);
        }
        var cooked = cookedWeights.of(own);
        var estimate = cooked.grams().map(grams -> grams * timesTheRecipe);
        if (cooked.plainFood()) {
            return new DishView.Pot(ingredients, nutrients, estimate.orElse(null), WeightSource.PLAIN_FOOD);
        }
        return usualWeightOfAServing(index, division, earlier)
                .map(grams -> new DishView.Pot(ingredients, nutrients, grams * servings, WeightSource.LIKE_LAST_TIME))
                .orElseGet(() -> new DishView.Pot(ingredients, nutrients, estimate.orElse(null),
                        estimate.isPresent() ? WeightSource.ESTIMATED : null));
    }

    private static Optional<Double> usualWeightOfAServing(int index, List<Set<Long>> division, List<CookedDish> earlier) {
        return Medians.of(earlier.stream()
                .filter(dish -> dish.isDividedLike(division) && dish.getParts().get(index).getGrams() != null)
                .limit(WEIGHINGS_COMPARED)
                .map(dish -> (double) dish.getParts().get(index).getGrams() / dish.getServings())
                .toList());
    }

    private static int potOf(LineNutrition line, List<Set<Long>> division) {
        var ingredientId = line.need().getIngredient().getId();
        for (var index = 1; index < division.size(); index++) {
            if (division.get(index).contains(ingredientId)) {
                return index;
            }
        }
        return 0;
    }
}
