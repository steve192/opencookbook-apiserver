package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.recipe.CookedRecipe;

public interface CookedRecipeRepository extends JpaRepository<CookedRecipe, CookedRecipe.Key> {

    /** The last day any of these people cooked each recipe; recipes none of them cooked are absent. */
    @Query("select c.recipeId as recipeId, max(c.cookedOn) as day from CookedRecipe c "
            + "where c.userId in :userIds group by c.recipeId")
    List<LastCooked> findLastCookedBy(Collection<Long> userIds);

    @Query("select distinct c.recipeId from CookedRecipe c where c.userId in :userIds and c.cookedOn = :day")
    List<Long> findRecipeIdsCookedOn(LocalDate day, Collection<Long> userIds);

    interface LastCooked {
        Long getRecipeId();

        LocalDate getDay();
    }
}
