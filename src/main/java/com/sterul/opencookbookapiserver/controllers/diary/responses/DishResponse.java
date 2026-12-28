package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.controllers.support.DisplayNames;
import com.sterul.opencookbookapiserver.services.diary.DishView;
import com.sterul.opencookbookapiserver.services.diary.WeightSource;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.RecipeNutrition;

/**
 * @param quality      UNAVAILABLE: too uncertain to show calories
 * @param pots         the first holds whatever has no pot of its own
 * @param lastServings what you had of it last, by eye
 * @param members      the others you can fill a plate for
 */
public record DishResponse(Long recipeId, String title, LocalDate cookedOn, int servings, RecipeNutrition.Status quality,
        List<Pot> pots, Float lastServings, List<Member> members) {

    /**
     * @param nutrients of everything in it
     * @param grams     of the finished food; null, like its source, where nothing says how heavy it is
     */
    public record Pot(List<PotIngredient> ingredients, Nutrients nutrients, Double grams, WeightSource source) {
    }

    public record PotIngredient(Long id, String name) {
    }

    public record Member(Long id, String name) {
    }

    public static DishResponse of(DishView dish) {
        return new DishResponse(dish.recipe().getId(), dish.recipe().getTitle(), dish.cookedOn(), dish.servings(),
                dish.status(), dish.pots().stream().map(DishResponse::pot).toList(), dish.lastServings(),
                dish.members().stream().map(member -> new Member(member.getUserId(), DisplayNames.of(member))).toList());
    }

    private static Pot pot(DishView.Pot pot) {
        return new Pot(pot.ingredients().stream()
                .map(ingredient -> new PotIngredient(ingredient.getId(), ingredient.getName())).toList(),
                Nutrients.of(pot.nutrients()), pot.grams(), pot.source());
    }
}
