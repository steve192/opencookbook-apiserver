package com.sterul.opencookbookapiserver.unit.services.selection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.entities.nutrition.NutritionQuality;
import com.sterul.opencookbookapiserver.entities.nutrition.RecipeNutritionSummary;
import com.sterul.opencookbookapiserver.entities.planning.PlanningProfile;
import com.sterul.opencookbookapiserver.entities.recipe.MacroStyle;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.planning.PantryBudget;
import com.sterul.opencookbookapiserver.services.planning.PlanCandidate;
import com.sterul.opencookbookapiserver.services.planning.PlanState;
import com.sterul.opencookbookapiserver.services.planning.terms.MacroFitTerm;
import com.sterul.opencookbookapiserver.services.selection.MatchResult;
import com.sterul.opencookbookapiserver.services.selection.ScoreTerm;
import com.sterul.opencookbookapiserver.services.suggestion.SuggestionCandidate;
import com.sterul.opencookbookapiserver.services.suggestion.SuggestionCriteria;
import com.sterul.opencookbookapiserver.services.suggestion.scoring.MacroFitScorer;

/** A style asked for raises the recipes of it, in suggestions as in week plans, and says nothing about unknown ones. */
class MacroStyleScoringTest {

    private static final RecipeNutritionSummary STEAK = nutrition(NutritionQuality.COMPLETE, 0, 20, 40);
    private static final RecipeNutritionSummary PASTA = nutrition(NutritionQuality.COMPLETE, 80, 5, 10);
    private static final RecipeNutritionSummary UNSURE = nutrition(NutritionQuality.INCOMPLETE, 0, 20, 40);

    @Test
    void suggestionsPreferTheStyle() {
        assertThat(suggested(STEAK)).hasValueSatisfying(term -> assertThat(term.value()).isPositive());
        assertThat(suggested(PASTA)).hasValueSatisfying(term -> assertThat(term.value()).isZero());
        assertThat(suggested(UNSURE)).isEmpty();
    }

    @Test
    void weekPlansPreferTheStyle() {
        assertThat(planned(STEAK)).hasValueSatisfying(term -> assertThat(term.value()).isPositive());
        assertThat(planned(PASTA)).hasValueSatisfying(term -> assertThat(term.value()).isZero());
        assertThat(planned(UNSURE)).isEmpty();
    }

    private static Optional<ScoreTerm> suggested(RecipeNutritionSummary nutrition) {
        var criteria = new SuggestionCriteria(null, null, null, null, null, null, MacroStyle.LOW_CARB, false, null, 5, 1,
                null);
        var candidate = new SuggestionCandidate(new Recipe(), new MatchResult(List.of(), List.of(), 0, 0));
        return new MacroFitScorer().score(candidate, nutrition, criteria);
    }

    private static Optional<ScoreTerm> planned(RecipeNutritionSummary nutrition) {
        var profile = PlanningProfile.builder().macroStyle(MacroStyle.LOW_CARB).build();
        var state = new PlanState(profile, PantryBudget.EMPTY, Set.of(), Map.of(), 1);
        var candidate = new PlanCandidate(new Recipe(), nutrition, null, Map.of(), Set.of());
        return new MacroFitTerm().score(candidate, null, state);
    }

    private static RecipeNutritionSummary nutrition(NutritionQuality quality, float carbs, float fat, float protein) {
        return RecipeNutritionSummary.builder().quality(quality)
                .perServing(NutrientValues.builder().carbohydrates(carbs).fat(fat).protein(protein).build()).build();
    }
}
