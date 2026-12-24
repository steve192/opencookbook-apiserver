package com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.catalogue.DatasetFoods;
import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;
import com.sterul.opencookbookapiserver.services.catalogue.matching.CatalogueMatcher;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader.IngredientLine;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutritionCalculator;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/**
 * One user's cookbook as the server keeps it, over the shipped catalogue: a line is read in the account's language,
 * there is one ingredient per name, and it is linked the first time the name comes up, as a fresh instance without
 * name rules links it.
 */
public final class EvaluationKitchen {

    private static final Map<String, CatalogueFood> FOODS = catalogueFoods();
    private static final IngredientLineReader LINE_READER = ShippedCatalogueDataset.ingredientLineReader();
    private static final NutritionCalculator CALCULATOR = ShippedCatalogueDataset.calculator();

    private final Map<String, Ingredient> ingredients = new HashMap<>();
    private String language;

    /** @param language the account's language; null where the server never learned it */
    public EvaluationKitchen(String language) {
        this.language = language;
    }

    /** The user picks another app language; ingredients they already have keep their links. */
    public void switchLanguage(String language) {
        this.language = language;
    }

    /** @param foodKey the food the line's ingredient is linked to, null where none */
    public record CookedLine(GoldRecipe.Line gold, String name, String foodKey, LineStatus status) {

        public enum Outcome {
            RIGHT,
            /** Linked to a food the line does not mean, without asking anybody. */
            SILENTLY_WRONG,
            /** Not linked although a food fits. */
            MISSED
        }

        public Outcome outcome() {
            if (gold.expected() == null) {
                throw new IllegalStateException("Nobody labelled " + gold);
            }
            if (foodKey == null) {
                return gold.expected().isEmpty() ? Outcome.RIGHT : Outcome.MISSED;
            }
            return gold.expected().contains(foodKey) ? Outcome.RIGHT : Outcome.SILENTLY_WRONG;
        }
    }

    /** @param lines in the recipe's order, a line the reader finds no ingredient in included without a name */
    public record CookedRecipe(GoldRecipe recipe, double kcalPerServing, List<CookedLine> lines) {
    }

    public CookedRecipe cook(GoldRecipe gold) {
        var needs = new ArrayList<IngredientNeed>();
        var read = new ArrayList<Optional<IngredientNeed>>();
        for (var line : gold.lines()) {
            var need = read(line).map(this::need);
            need.ifPresent(needs::add);
            read.add(need);
        }
        var recipe = new Recipe();
        recipe.setServings(gold.servings());
        recipe.setNeededIngredients(needs);
        var nutrition = CALCULATOR.calculate(recipe);

        var lines = new ArrayList<CookedLine>();
        var calculated = nutrition.lines().iterator();
        for (var index = 0; index < gold.lines().size(); index++) {
            var line = gold.lines().get(index);
            lines.add(read.get(index)
                    .map(need -> {
                        var food = need.getIngredient().getCatalogueFood();
                        var calculation = calculated.next();
                        return new CookedLine(line, need.getIngredient().getName(), food == null ? null : food.getCatalogueKey(),
                                calculation.status());
                    })
                    .orElse(new CookedLine(line, null, null, LineStatus.UNLINKED)));
        }
        return new CookedRecipe(gold, nutrition.values().energyKcal(), lines);
    }

    private Optional<IngredientLine> read(GoldRecipe.Line line) {
        return line.written() != null
                ? LINE_READER.read(line.written(), language)
                : LINE_READER.read(line.amount(), line.unit(), line.name(), "", language);
    }

    private IngredientNeed need(IngredientLine line) {
        return IngredientNeed.builder()
                .amount(line.amount())
                .unit(line.unit())
                .note(line.note())
                .ingredient(ingredients.computeIfAbsent(IngredientNames.tidy(line.name()), this::linkedIngredient))
                .build();
    }

    private Ingredient linkedIngredient(String name) {
        var ingredient = Ingredient.builder().name(name).build();
        ShippedCatalogueMatcher.MATCHER.match(name, language).ifPresent(candidate -> ingredient.linkAutomatically(
                FOODS.get(candidate.foodKey()), (float) candidate.confidence(), CatalogueMatcher.VERSION, Instant.EPOCH, null));
        return ingredient;
    }

    /** Every food of the shipped dataset as a catalogue food, with its base. */
    private static Map<String, CatalogueFood> catalogueFoods() {
        var shipped = ShippedCatalogueDataset.READER.catalogue().foods();
        var foods = new HashMap<String, CatalogueFood>();
        for (var food : shipped) {
            var entity = CatalogueFood.builder().catalogueKey(food.key()).origin(CatalogueFood.Origin.DATASET).build();
            DatasetFoods.copyInto(food, entity);
            foods.put(food.key(), entity);
        }
        shipped.stream().filter(food -> food.variantOf() != null)
                .forEach(food -> foods.get(food.key()).setVariantOf(foods.get(food.variantOf())));
        return foods;
    }
}
