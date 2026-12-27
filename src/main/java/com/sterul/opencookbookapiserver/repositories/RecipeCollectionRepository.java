package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;
import com.sterul.opencookbookapiserver.repositories.projections.RecipeInCollection;

public interface RecipeCollectionRepository extends JpaRepository<RecipeCollection, Long> {
    List<RecipeCollection> findByOwnerUserIdInOrderById(Collection<Long> ownerIds);

    Optional<RecipeCollection> findByIdAndOwner(Long id, CookpalUser owner);

    void deleteAllByOwner(CookpalUser owner);

    @Query("select new com.sterul.opencookbookapiserver.repositories.projections.RecipeInCollection("
            + "recipeId, collection.id, collection.title) from RecipeCollection collection "
            + "join collection.recipeIds recipeId where recipeId in :recipeIds order by collection.id")
    List<RecipeInCollection> findCollectionsOf(@Param("recipeIds") Collection<Long> recipeIds);
}
