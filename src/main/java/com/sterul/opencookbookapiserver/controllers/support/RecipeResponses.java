package com.sterul.opencookbookapiserver.controllers.support;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.controllers.responses.NutritionSummaryResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.CookedRecipeService;
import com.sterul.opencookbookapiserver.services.FavouriteRecipeService;
import com.sterul.opencookbookapiserver.services.ReadableRecipe;

@Component
public class RecipeResponses {

    private final NutritionSummaries summaries;
    private final FavouriteRecipeService favourites;
    private final CookedRecipeService cookedRecipes;

    public RecipeResponses(NutritionSummaries summaries, FavouriteRecipeService favourites,
            CookedRecipeService cookedRecipes) {
        this.summaries = summaries;
        this.favourites = favourites;
        this.cookedRecipes = cookedRecipes;
    }

    public RecipeResponse of(Recipe recipe) {
        var response = RecipeResponse.fromEntity(recipe);
        response.setNutrition(nutritionOf(recipe));
        return response;
    }

    /** Adds whose recipe it is and what the reader did with it; a share or an unsaved import has no reader and leaves all of it null. */
    public RecipeResponse forReader(Recipe recipe, CookpalUser reader) {
        return forReader(recipe, reader, favourites.recipeIdsOf(reader), cookedRecipes.lastCookedFor(reader));
    }

    public List<RecipeResponse> inCookbookOf(List<ReadableRecipe> cookbook, CookpalUser reader) {
        var favouriteIds = favourites.recipeIdsOf(reader);
        var lastCooked = cookedRecipes.lastCookedFor(reader);
        return cookbook.stream().map(readable -> {
            var response = forReader(readable.recipe(), reader, favouriteIds, lastCooked);
            response.setHouseholdIds(readable.householdIds());
            return response;
        }).toList();
    }

    private RecipeResponse forReader(Recipe recipe, CookpalUser reader, Set<Long> favouriteIds,
            Map<Long, LocalDate> lastCooked) {
        var response = of(recipe);
        var mine = recipe.isOwnedBy(reader);
        response.setMine(mine);
        response.setOwnerDisplayName(mine ? null : DisplayNames.of(recipe.getOwner()));
        response.setFavourite(favouriteIds.contains(recipe.getId()));
        response.setLastCookedOn(lastCooked.get(recipe.getId()));
        return response;
    }

    /** Null while the catalogue is not ready, and for unsaved imports, which are not linked yet. */
    public NutritionSummaryResponse nutritionOf(Recipe recipe) {
        if (recipe.getId() == null) {
            return null;
        }
        return summaries.of(recipe).orElse(null);
    }
}
