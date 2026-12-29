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
    private final DishContents contents;

    DishPots(CookedWeights cookedWeights, DishContents contents) {
        this.cookedWeights = cookedWeights;
        this.contents = contents;
    }

    /**
     * @param lines   what went into the dish
     * @param earlier dishes of the recipe, the latest first
     */
    List<DishView.Pot> of(CookedDish dish, List<Set<Long>> division, List<LineNutrition> lines, List<CookedDish> earlier) {
        return IntStream.range(0, division.size())
                .mapToObj(index -> pot(index, dish, division, lines, earlier))
                .toList();
    }

    private DishView.Pot pot(int index, CookedDish dish, List<Set<Long>> division, List<LineNutrition> lines,
            List<CookedDish> earlier) {
        var own = inPot(index, division, lines);
        var nutrients = own.stream().map(LineNutrition::values).reduce(NutrientAmounts.NONE, NutrientAmounts::plus);
        var ingredients = own.stream().map(line -> line.need().getIngredient()).distinct().toList();
        var weighed = dish.isDividedLike(division) ? dish.getParts().get(index).getGrams() : null;
        if (weighed != null) {
            return new DishView.Pot(ingredients, nutrients, weighed.doubleValue(), WeightSource.WEIGHED);
        }
        var cooked = cookedWeights.of(own);
        if (cooked.plainFood()) {
            return new DishView.Pot(ingredients, nutrients, cooked.grams().orElse(null), WeightSource.PLAIN_FOOD);
        }
        return usualGrams(index, dish, own, division, earlier)
                .map(grams -> new DishView.Pot(ingredients, nutrients, grams, WeightSource.LIKE_LAST_TIME))
                .orElseGet(() -> new DishView.Pot(ingredients, nutrients, cooked.grams().orElse(null),
                        cooked.grams().isPresent() ? WeightSource.ESTIMATED : null));
    }

    private Optional<Double> usualGrams(int index, CookedDish dish, List<LineNutrition> own, List<Set<Long>> division,
            List<CookedDish> earlier) {
        return Medians.of(earlier.stream()
                .filter(last -> last.isDividedLike(division) && last.getParts().get(index).getGrams() != null)
                .limit(WEIGHINGS_COMPARED)
                .map(last -> last.getParts().get(index).getGrams()
                        * timesAsMuch(dish, own, last, inPot(index, division, contents.of(last).lines())))
                .toList());
    }

    /** By what went in, so more or other ingredients weigh accordingly; by servings where nobody knows what that weighs. */
    private static double timesAsMuch(CookedDish dish, List<LineNutrition> own, CookedDish last, List<LineNutrition> lastOwn) {
        var raw = rawGrams(own);
        var lastRaw = rawGrams(lastOwn);
        return raw > 0 && lastRaw > 0 ? raw / lastRaw : (double) dish.getServings() / last.getServings();
    }

    private static double rawGrams(List<LineNutrition> lines) {
        return lines.stream().filter(line -> line.grams() != null).mapToDouble(LineNutrition::grams).sum();
    }

    private static List<LineNutrition> inPot(int index, List<Set<Long>> division, List<LineNutrition> lines) {
        return lines.stream().filter(line -> potOf(line, division) == index).toList();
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
