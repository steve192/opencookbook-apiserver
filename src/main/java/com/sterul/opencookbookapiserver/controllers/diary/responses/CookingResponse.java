package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.DishState;
import com.sterul.opencookbookapiserver.services.diary.CookingView;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineNutrition;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;

/**
 * A dish as it is cooked.
 *
 * @param recipeId    null for a dish without a recipe
 * @param title       empty for a dish nobody named
 * @param remembered  for the recipe's next time, or as a recipe where there was none
 * @param nutrients   of the whole dish, as far as they are known
 * @param ingredients none for a recipe cooked as written
 */
public record CookingResponse(Long id, Long recipeId, String title, LocalDate cookedOn, int servings, DishState state,
        boolean remembered, Long potId, Nutrients nutrients, List<Ingredient> ingredients) {

    /**
     * @param step          the step it was added in; null for the recipe's own
     * @param product       null where the ingredient's average values count
     * @param per100        null where no calories are known
     * @param energyKcal    of all that is used of it; null where nobody knows
     * @param worthScanning whether its package may say something else than the average that counts
     * @param status        null for one left out
     * @param warns         whether something noticeable is not counted
     * @param written       what the recipe says; null for an added one
     */
    public record Ingredient(String id, String name, Float amount, String unit, String note, boolean leftOut, Integer step,
            Product product, Per100 per100, Double energyKcal, boolean worthScanning, LineStatus status, boolean warns, Written written) {
    }

    public record Product(Long id, String name, Float packageSize, DiaryUnit unit) {

        private static Product of(DiaryFood food) {
            return food == null ? null
                    : new Product(food.getId(), food.getName(), food.getPackageSize(), food.getUnit());
        }
    }

    public record Per100(Float energyKcal, DiaryUnit unit) {
    }

    /** @param index of the recipe's ingredients, from 0 */
    public record Written(int index, String name, Float amount, String unit) {
    }

    public static CookingResponse of(CookingView cooking) {
        var dish = cooking.dish();
        return new CookingResponse(dish.getId(), dish.getRecipe() == null ? null : dish.getRecipe().getId(), dish.name(),
                dish.getCookedOn(), dish.getServings(), dish.getState(), dish.isRemembered(),
                dish.getPot() == null ? null : dish.getPot().getId(), Nutrients.of(cooking.nutrients()),
                cooking.lines().stream().map(CookingResponse::ingredient).toList());
    }

    private static Ingredient ingredient(CookingView.Line line) {
        var used = line.ingredient();
        var counted = line.counted();
        var per100 = per100(used.getDiaryFood(), counted);
        return new Ingredient(used.getId(), used.getIngredient().getName(), used.getAmount(), used.getUnit(), used.getNote(),
                used.isLeftOut(), used.getStep(), Product.of(used.getDiaryFood()), per100,
                energyKcal(per100, counted), line.worthScanning(), counted == null ? null : counted.status(),
                counted != null && counted.warns(), written(line.written()));
    }

    private static Per100 per100(DiaryFood product, LineNutrition counted) {
        if (product != null) {
            return new Per100(product.nutrients().getEnergyKcal(), product.getUnit());
        }
        return counted == null || counted.food() == null ? null
                : new Per100(counted.food().getNutrients().getEnergyKcal(), DiaryUnit.GRAM);
    }

    private static Double energyKcal(Per100 per100, LineNutrition counted) {
        return per100 == null || per100.energyKcal() == null || counted == null || counted.status() != LineStatus.RESOLVED ? null
                : counted.values().energyKcal();
    }

    private static Written written(CookingView.Written written) {
        return written == null ? null : new Written(written.index(), written.need().getIngredient().getName(),
                written.amount(), written.need().getUnit());
    }
}
