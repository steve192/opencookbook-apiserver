package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.projections.KeyCount;
import com.sterul.opencookbookapiserver.repositories.projections.OwnerCount;
import com.sterul.opencookbookapiserver.repositories.projections.RecipeLine;

import jakarta.persistence.LockModeType;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    List<Recipe> findByOwner(CookpalUser owner);

    /** Lazy parts are filled in batches ({@code default_batch_fetch_size}), whole cookbooks at a time. */
    List<Recipe> findByOwnerUserIdIn(Collection<Long> ownerIds);

    @Query("select recipe.id from Recipe recipe where recipe.owner.userId in :ownerIds")
    Set<Long> findIdsByOwners(@Param("ownerIds") Collection<Long> ownerIds);

    @Query("select recipe.id from Recipe recipe where recipe.owner.userId in :ownerIds and recipe.id in :ids")
    Set<Long> findIdsByOwnersAmong(@Param("ownerIds") Collection<Long> ownerIds, @Param("ids") Collection<Long> ids);

    /**
     * Loads a recipe and holds it against concurrent writers until the transaction ends, for
     * decisions made by reading and then writing.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Recipe> findForUpdateById(Long id);

    @Query("select distinct recipe from Recipe recipe join recipe.neededIngredients need where need.ingredient.id in :ingredientIds")
    List<Recipe> findUsingIngredients(@Param("ingredientIds") Collection<Long> ingredientIds, Pageable page);

    @Query("select distinct recipe from Recipe recipe join recipe.neededIngredients need where need.id in :needIds")
    List<Recipe> findUsingNeeds(@Param("needIds") Collection<Long> needIds, Pageable page);

    @Query("select new com.sterul.opencookbookapiserver.repositories.projections.RecipeLine(recipe.id, recipe.title, need) "
            + "from Recipe recipe join recipe.neededIngredients need where need.ingredient.id in :ingredientIds")
    List<RecipeLine> findLinesUsingIngredients(@Param("ingredientIds") Collection<Long> ingredientIds);

    @Query("select distinct recipe from Recipe recipe left join fetch recipe.neededIngredients need "
            + "left join fetch need.ingredient ingredient left join fetch ingredient.catalogueFood")
    List<Recipe> findAllWithIngredients();

    /**
     * These owners' recipes with everything suggestion and planning match on. A pool is small enough
     * to narrow in memory, which keeps the matching rules in one place instead of also in JPQL.
     */
    @Query("select distinct recipe from Recipe recipe left join fetch recipe.neededIngredients need "
            + "left join fetch need.ingredient ingredient left join fetch ingredient.catalogueFood "
            + "where recipe.owner.userId in :ownerIds")
    List<Recipe> findByOwnersWithIngredients(@Param("ownerIds") Collection<Long> ownerIds);

    @Query("select recipe.owner.userId as userId, count(recipe) as count from Recipe recipe "
            + "where recipe.owner is not null group by recipe.owner.userId")
    List<OwnerCount> countGroupedByOwner();

    @Query(value = "select count(*) from recipe where recipe_source ~* '^https?://'", nativeQuery = true)
    long countWithSourceLink();

    /** Hosts of the recipes' source links, lowercased as the import log keeps them, most frequent first. */
    @Query(value = "select substring(lower(recipe_source) from '^https?://(?:[^@/?#]*@)?([^/?#:]+)') as key, "
            + "count(*) as count from recipe where recipe_source ~* '^https?://' group by 1 order by 2 desc "
            + "limit :limit", nativeQuery = true)
    List<KeyCount> countBySourceHost(@Param("limit") int limit);
}
