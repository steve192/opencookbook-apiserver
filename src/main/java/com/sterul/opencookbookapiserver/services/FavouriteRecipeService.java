package com.sterul.opencookbookapiserver.services;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.FavouriteRecipe;
import com.sterul.opencookbookapiserver.repositories.FavouriteRecipeRepository;

/** Everybody's own, also among the recipes of other household members. */
@Service
@Transactional
public class FavouriteRecipeService {
    private final FavouriteRecipeRepository favourites;
    private final RecipeService recipes;

    public FavouriteRecipeService(FavouriteRecipeRepository favourites, RecipeService recipes) {
        this.favourites = favourites;
        this.recipes = recipes;
    }

    @Transactional(readOnly = true)
    public Set<Long> recipeIdsOf(CookpalUser reader) {
        return favourites.findRecipeIdsOf(reader.getUserId());
    }

    public void add(Long recipeId, CookpalUser reader) {
        favourites.save(new FavouriteRecipe(reader.getUserId(), recipes.getRecipeFor(recipeId, reader).getId()));
    }

    public void remove(Long recipeId, CookpalUser reader) {
        favourites.deleteById(new FavouriteRecipe.Key(reader.getUserId(), recipeId));
    }
}
