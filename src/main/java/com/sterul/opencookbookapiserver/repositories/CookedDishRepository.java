package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

public interface CookedDishRepository extends JpaRepository<CookedDish, Long> {

    /** Somebody's own and their household's may both be there; the latest counts. */
    @Query("select dish from CookedDish dish where dish.recipe = :recipe and dish.cookedOn = :cookedOn "
            + "and (dish.owner = :user or dish.household in :households) order by dish.id desc limit 1")
    Optional<CookedDish> findOn(Recipe recipe, LocalDate cookedOn, CookpalUser user, Collection<Household> households);

    /** The latest first. */
    @Query("select dish from CookedDish dish where dish.recipe = :recipe "
            + "and (dish.owner = :user or dish.household in :households) order by dish.cookedOn desc, dish.id desc")
    List<CookedDish> findOf(Recipe recipe, CookpalUser user, Collection<Household> households, Limit limit);
}
