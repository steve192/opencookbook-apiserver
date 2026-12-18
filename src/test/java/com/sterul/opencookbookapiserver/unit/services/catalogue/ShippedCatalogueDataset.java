package com.sterul.opencookbookapiserver.unit.services.catalogue;

import com.sterul.opencookbookapiserver.services.catalogue.NonFoodItems;
import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;
import com.sterul.opencookbookapiserver.services.ingredients.IngredientLineReader;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.GramsResolver;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.NutritionCalculator;
import com.sterul.opencookbookapiserver.services.nutrition.calculation.SparingUses;
import com.sterul.opencookbookapiserver.unit.services.catalogue.matching.ShippedCatalogueMatcher;

/** The dataset shipped in the jar, for unit tests that run without Spring. */
public final class ShippedCatalogueDataset {

    public static final CatalogueDatasetReader READER = new CatalogueDatasetReader();
    public static final UnitLexicon UNIT_LEXICON = new UnitLexicon(READER);
    public static final NonFoodItems NON_FOOD = new NonFoodItems(READER);

    private ShippedCatalogueDataset() {
    }

    public static NutritionCalculator calculator() {
        return new NutritionCalculator(new GramsResolver(UNIT_LEXICON), new SparingUses(READER));
    }

    /** Over the shipped matcher, whose index takes a few seconds to build. */
    public static IngredientLineReader ingredientLineReader() {
        return new IngredientLineReader(UNIT_LEXICON, ShippedCatalogueMatcher.MATCHER);
    }
}
