package com.sterul.opencookbookapiserver.repositories;

import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.recipe.FavouriteRecipe;

public interface FavouriteRecipeRepository extends JpaRepository<FavouriteRecipe, FavouriteRecipe.Key> {

    @Query("select f.recipeId from FavouriteRecipe f where f.userId = :userId")
    Set<Long> findRecipeIdsOf(Long userId);
}
