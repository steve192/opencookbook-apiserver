package com.sterul.opencookbookapiserver.services.suggestion.scoring;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.nutrition.RecipeNutritionSummary;
import com.sterul.opencookbookapiserver.services.selection.NutritionFit;
import com.sterul.opencookbookapiserver.services.selection.ScoreTerm;
import com.sterul.opencookbookapiserver.services.suggestion.NutritionAwareScorer;
import com.sterul.opencookbookapiserver.services.suggestion.SuggestionCandidate;
import com.sterul.opencookbookapiserver.services.suggestion.SuggestionCriteria;

/** Whether a recipe is of the style the cook wants: low carb, low fat or high protein. */
@Component
public class MacroFitScorer implements NutritionAwareScorer {

    public static final String TERM = "macroFit";
    private static final double WEIGHT = 0.3;

    @Override
    public Optional<ScoreTerm> score(SuggestionCandidate candidate, RecipeNutritionSummary nutrition,
            SuggestionCriteria criteria) {
        return NutritionFit.isOfStyle(nutrition, criteria.macroStyle())
                .map(fits -> new ScoreTerm(TERM, fits ? WEIGHT : 0));
    }
}
