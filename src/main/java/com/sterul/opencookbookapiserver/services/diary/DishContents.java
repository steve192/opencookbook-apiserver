package com.sterul.opencookbookapiserver.services.diary;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.FoodLine;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutritionCalculator;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.RecipeNutrition;

/** What went into a dish: what somebody entered while cooking, or else what its recipe says. */
@Component
class DishContents {

    private final NutritionCalculator calculator;

    DishContents(NutritionCalculator calculator) {
        this.calculator = calculator;
    }

    /** @param lines for all of the dish; the ones somebody entered in the order they have there */
    record Contents(RecipeNutrition.Status status, List<LineNutrition> lines) {
    }

    Contents of(CookedDish dish) {
        if (dish.isCookedAsWritten()) {
            var recipe = calculator.calculate(dish.getRecipe());
            return new Contents(recipe.status(), recipe.lines().stream().map(line -> line.times(dish.timesTheRecipe())).toList());
        }
        var entered = calculator.calculate(dish.usedIngredients().stream()
                .map(line -> new FoodLine(line.asNeed(), line.getNoteAmount(), line.getDiaryFood())).toList(), dish.getServings());
        return new Contents(entered.status(), entered.lines());
    }

    /** The heaviest, for a picture of a dish that has no photo; empty where the recipe has one or no food is known. */
    Optional<CatalogueFood> mainFood(CookedDish dish) {
        return dish.getRecipe() != null ? Optional.empty()
                : of(dish).lines().stream().filter(line -> line.grams() != null && line.food() != null)
                        .max(Comparator.comparingDouble(LineNutrition::grams)).map(LineNutrition::food);
    }
}
