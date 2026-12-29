package com.sterul.opencookbookapiserver.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.CookedRecipe;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.CookedRecipeRepository;
import com.sterul.opencookbookapiserver.repositories.SqlLike;
import com.sterul.opencookbookapiserver.repositories.projections.RecipeOnDay;
import com.sterul.opencookbookapiserver.repositories.CookedRecipeRepository.LastCooked;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;

/** Who cooked what and when. What members of a household cook counts for the others who share it. */
@Service
@Transactional
public class CookedRecipeService {
    private final CookedRecipeRepository cookedRecipes;
    private final RecipeService recipes;
    private final CookbookAccess cookbookAccess;
    private final Clock clock;

    public CookedRecipeService(CookedRecipeRepository cookedRecipes, RecipeService recipes,
            CookbookAccess cookbookAccess, Clock clock) {
        this.cookedRecipes = cookedRecipes;
        this.recipes = recipes;
        this.cookbookAccess = cookbookAccess;
        this.clock = clock;
    }

    /** By recipe id; recipes never cooked are absent. */
    @Transactional(readOnly = true)
    public Map<Long, LocalDate> lastCookedFor(CookpalUser reader) {
        return cookedRecipes.findLastCookedBy(cookbookAccess.cooksCountingFor(reader)).stream()
                .collect(Collectors.toMap(LastCooked::getRecipeId, LastCooked::getDay));
    }

    /** What was cooked on a day by whoever's cooking counts for this reader. */
    @Transactional(readOnly = true)
    public List<Recipe> cookedOn(LocalDate day, CookpalUser reader) {
        return cookedRecipes.findRecipeIdsCookedOn(day, cookbookAccess.cooksCountingFor(reader)).stream()
                .flatMap(recipeId -> recipes.findRecipeFor(recipeId, reader).stream())
                .toList();
    }

    /**
     * What was cooked before a day, the latest first.
     *
     * @param text part of the title as {@link SqlLike} gives it
     */
    @Transactional(readOnly = true)
    public List<RecipeOnDay> cookedBefore(LocalDate day, String text, CookpalUser reader, Limit limit) {
        return cookedRecipes.findNamedBefore(day, text, cookbookAccess.cooksCountingFor(reader),
                cookbookAccess.visibleOwnerIds(reader), limit);
    }

    /** @param day the cook's own calendar day, which may be a day ahead of the server's */
    public void add(Long recipeId, LocalDate day, CookpalUser cook) {
        if (day.isAfter(LocalDate.now(clock).plusDays(1))) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Cooked in the future");
        }
        cookedRecipes.save(new CookedRecipe(cook.getUserId(), recipes.getRecipeFor(recipeId, cook).getId(), day));
    }

    public void remove(Long recipeId, LocalDate day, CookpalUser cook) {
        cookedRecipes.deleteById(new CookedRecipe.Key(cook.getUserId(), recipeId, day));
    }
}
