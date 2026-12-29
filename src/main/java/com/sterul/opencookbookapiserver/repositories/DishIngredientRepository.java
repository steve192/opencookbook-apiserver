package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DishIngredient;

public interface DishIngredientRepository extends JpaRepository<DishIngredient, String> {

    @Modifying(flushAutomatically = true)
    @Query("update DishIngredient line set line.product = :target where line.product in :sources")
    void moveToProduct(Collection<DiaryProduct> sources, DiaryProduct target);

    @Modifying(flushAutomatically = true)
    @Query("update DishIngredient line set line.ingredient = :target where line.ingredient = :source")
    void moveToIngredient(Ingredient source, Ingredient target);

    @Modifying(flushAutomatically = true)
    @Query("update DishIngredient line set line.recipeIngredient = :target where line.recipeIngredient = :source")
    void moveToRecipeIngredient(Ingredient source, Ingredient target);
}
