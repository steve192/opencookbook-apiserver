package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.recipe.CookedRecipe;
import com.sterul.opencookbookapiserver.repositories.projections.RecipeOnDay;

public interface CookedRecipeRepository extends JpaRepository<CookedRecipe, CookedRecipe.Key> {

    /** The last day any of these people cooked each recipe; recipes none of them cooked are absent. */
    @Query("select c.recipeId as recipeId, max(c.cookedOn) as day from CookedRecipe c "
            + "where c.userId in :userIds group by c.recipeId")
    List<LastCooked> findLastCookedBy(Collection<Long> userIds);

    @Query("select distinct c.recipeId from CookedRecipe c where c.userId in :userIds and c.cookedOn = :day")
    List<Long> findRecipeIdsCookedOn(LocalDate day, Collection<Long> userIds);

    /** The latest first; {@code text} as {@link SqlLike} gives it. */
    @Query("select distinct new com.sterul.opencookbookapiserver.repositories.projections.RecipeOnDay(recipe, c.cookedOn) "
            + "from CookedRecipe c join Recipe recipe on recipe.id = c.recipeId "
            + "where c.userId in :userIds and c.cookedOn < :day and recipe.owner.userId in :readableOwnerIds "
            + "and lower(recipe.title) like concat('%', lower(:text), '%') escape '!' order by c.cookedOn desc, recipe.id")
    List<RecipeOnDay> findNamedBefore(LocalDate day, String text, Collection<Long> userIds, Collection<Long> readableOwnerIds,
            Limit limit);

    interface LastCooked {
        Long getRecipeId();

        LocalDate getDay();
    }
}
