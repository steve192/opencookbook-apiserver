package com.sterul.opencookbookapiserver.services.nutrition.calculation;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.catalogue.matching.ConfidenceBand;

/**
 * Estimates a recipe's nutrients on demand; never stored. A line warns by impact:
 * - unknown unit or piece weight, unless the food is negligible;
 * - unlinked, if even as rich as fat it could be a noticeable share, or its amount is unmeasurable;
 * - no amount on a rich food ("etwas Öl");
 * - uncertain and a noticeable share of the energy.
 * Lines used only a little ("Mehl für die Form") never warn for being unlinked or without amount.
 */
@Service
public class NutritionCalculator {

    static final double RICH_KCAL_PER_100_G = 100;
    static final double NOTICEABLE_SHARE = 0.10;
    /** Pure fat: the most an unknown food can contain. */
    static final double RICHEST_KCAL_PER_GRAM = 9.0;

    private final GramsResolver gramsResolver;
    private final SparingUses sparingUses;

    public NutritionCalculator(GramsResolver gramsResolver, SparingUses sparingUses) {
        this.gramsResolver = gramsResolver;
        this.sparingUses = sparingUses;
    }

    public RecipeNutrition calculate(Recipe recipe) {
        return calculate(recipe.getNeededIngredients().stream().map(FoodLine::of).toList(), recipe.getServings());
    }

    public RecipeNutrition calculate(List<FoodLine> foods, int servings) {
        var provisional = foods.stream().map(this::line).toList();
        var total = provisional.stream().map(LineNutrition::values).reduce(NutrientAmounts.NONE, NutrientAmounts::plus);
        var lines = provisional.stream().map(line -> byImpact(line, total.energyKcal())).toList();
        var warnings = (int) lines.stream().filter(LineNutrition::warns).count();
        return new RecipeNutrition(
                servings > 0 ? RecipeNutrition.Basis.SERVING : RecipeNutrition.Basis.RECIPE,
                status(lines, warnings),
                servings > 0 ? total.dividedBy(servings) : total,
                warnings,
                lines);
    }

    private LineNutrition byImpact(LineNutrition line, double recipeKcal) {
        if (line.status() == LineStatus.RESOLVED && !line.flags().isEmpty()) {
            return line.warning(recipeKcal > 0 && line.values().energyKcal() >= NOTICEABLE_SHARE * recipeKcal);
        }
        if (line.status() == LineStatus.UNLINKED && line.warns()) {
            var need = line.need();
            return gramsResolver.weightWithoutFood(need.getAmount(), need.getUnit())
                    .map(grams -> line.warning(recipeKcal <= 0 || grams * RICHEST_KCAL_PER_GRAM >= NOTICEABLE_SHARE * recipeKcal))
                    .orElse(line);
        }
        return line;
    }

    private LineNutrition line(FoodLine line) {
        var ingredient = line.need().getIngredient();
        if (line.product() == null && ingredient.isExcludedFromNutrition()) {
            return unresolved(line, LineStatus.EXCLUDED, false);
        }
        var food = line.food();
        var sparing = sparingUses.isSparing(ingredient.getName());
        if (food == null && line.product() == null) {
            return unresolved(line, LineStatus.UNLINKED, !sparing);
        }
        var negligible = food != null && food.isNegligible();
        var per100g = line.valuesPer100g();
        var amount = weigh(line);
        return switch (amount.status()) {
            case RESOLVED -> new LineNutrition(line.need(), food, LineStatus.RESOLVED, amount.grams(),
                    NutrientAmounts.of(per100g, amount.grams()), flagsOf(line, amount), amount.ownPortion(), false);
            case NO_AMOUNT -> unresolved(line, LineStatus.NO_AMOUNT, !negligible && isRich(per100g) && !sparing);
            default -> unresolved(line, amount.status(), !negligible);
        };
    }

    /** Through what the note was written for, as sizes in it are often of all pieces together. */
    private AmountInGrams weigh(FoodLine line) {
        var need = line.need();
        if (line.product() != null && need.getAmount() != null) {
            var size = gramsResolver.sizeOfOne(need.getUnit(), line.product());
            if (size.isPresent()) {
                return weigh(line.holding(size.get()));
            }
        }
        var ofNote = line.noteAmount() == null || need.getAmount() == null || line.noteAmount() == 0
                ? need.getAmount() : line.noteAmount();
        var weight = line.food() == null
                ? gramsResolver.weightWithoutFood(ofNote, need.getUnit())
                        .map(grams -> AmountInGrams.resolved(grams, EnumSet.noneOf(LineFlag.class)))
                        .orElseGet(() -> AmountInGrams.unresolved(ofNote == null ? LineStatus.NO_AMOUNT : LineStatus.NO_PORTION))
                : gramsResolver.resolve(ofNote, need.getUnit(), need.getNote(), line.food(),
                        need.getIngredient().getPortionOverrides());
        return Objects.equals(ofNote, need.getAmount()) ? weight : weight.times((double) need.getAmount() / ofNote);
    }

    private static Set<LineFlag> flagsOf(FoodLine line, AmountInGrams amount) {
        var flags = EnumSet.noneOf(LineFlag.class);
        flags.addAll(amount.flags());
        if (line.product() == null) {
            if (isUncertainLink(line.need().getIngredient())) {
                flags.add(LineFlag.LOW_CONFIDENCE);
            }
        } else if (line.product().getUnit() == DiaryUnit.MILLILITRE) {
            // Its values are for millilitres, so nobody has to know what they weigh.
            flags.remove(LineFlag.VOLUME_WITHOUT_DENSITY);
        }
        return flags;
    }

    /** UNAVAILABLE when at least half of the lines that matter (resolved or warning) warn. */
    private static RecipeNutrition.Status status(List<LineNutrition> lines, int warnings) {
        var mattering = lines.stream().filter(line -> line.status() == LineStatus.RESOLVED || line.warns()).count();
        if (mattering == 0 || warnings * 2 >= mattering) {
            return RecipeNutrition.Status.UNAVAILABLE;
        }
        return warnings == 0 ? RecipeNutrition.Status.COMPLETE : RecipeNutrition.Status.INCOMPLETE;
    }

    /** Nobody has looked at the food it was linked to, and it may well be another one. */
    public static boolean isUncertainLink(Ingredient ingredient) {
        return ingredient.getLinkSource() == Ingredient.LinkSource.AUTO && ingredient.getLinkConfidence() != null
                && ConfidenceBand.of(ingredient.getLinkConfidence()) != ConfidenceBand.SILENT;
    }

    private static boolean isRich(NutrientValues per100g) {
        var energy = per100g.getEnergyKcal();
        return energy != null && energy >= RICH_KCAL_PER_100_G;
    }

    private static LineNutrition unresolved(FoodLine line, LineStatus status, boolean warns) {
        return new LineNutrition(line.need(), line.food(), status, null, NutrientAmounts.NONE, EnumSet.noneOf(LineFlag.class),
                false, warns);
    }
}
