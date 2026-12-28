package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

import jakarta.persistence.LockModeType;

public interface CookedDishRepository extends JpaRepository<CookedDish, Long> {

    String OF_SOMEBODY = "select dish from CookedDish dish where (dish.owner = :user or dish.household in :households) and ";

    String TRACKED = "(dish.state <> com.sterul.opencookbookapiserver.entities.diary.DishState.FINISHED and dish.cookedOn <= :day "
            + "or dish.finishedOn between :since and :day)";

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CookedDish> findForUpdateById(Long id);

    /** Somebody's own and their household's may both be there; the latest counts. */
    @Query(OF_SOMEBODY + "dish.recipe = :recipe and dish.cookedOn = :cookedOn order by dish.id desc limit 1")
    Optional<CookedDish> findOn(Recipe recipe, LocalDate cookedOn, CookpalUser user, Collection<Household> households);

    /** The latest first. */
    @Query(OF_SOMEBODY + "dish.recipe = :recipe order by dish.cookedOn desc, dish.id desc")
    List<CookedDish> findOf(Recipe recipe, CookpalUser user, Collection<Household> households, Limit limit);

    @Query(OF_SOMEBODY + "dish.recipe = :recipe and dish.remembered = true order by dish.cookedOn desc, dish.id desc limit 1")
    Optional<CookedDish> findLastRemembered(Recipe recipe, CookpalUser user, Collection<Household> households);

    @Query(OF_SOMEBODY + "dish.recipe is null and dish.plannedMealId = :mealId order by dish.id desc limit 1")
    Optional<CookedDish> findOfMeal(String mealId, CookpalUser user, Collection<Household> households);

    /** Tracked while cooking and not eaten yet, or first eaten since a day; the latest first. */
    @Query(OF_SOMEBODY + TRACKED + " order by dish.cookedOn desc, dish.id desc")
    List<CookedDish> findTracked(LocalDate since, LocalDate day, CookpalUser user, Collection<Household> households);

    /** @param text as {@link SqlLike} gives it */
    @Query("select dish from CookedDish dish left join fetch dish.recipe recipe "
            + "where (dish.owner = :user or dish.household in :households) and dish.cookedOn < :day "
            + "and (recipe is null or recipe.owner.userId in :readableOwnerIds) "
            + "and dish.state <> com.sterul.opencookbookapiserver.entities.diary.DishState.COOKING "
            + "and lower(coalesce(recipe.title, dish.title)) like concat('%', lower(:text), '%') escape '!' "
            + "order by dish.cookedOn desc, dish.id desc")
    List<CookedDish> findNamedBefore(LocalDate day, String text, CookpalUser user, Collection<Household> households,
            Collection<Long> readableOwnerIds, Limit limit);

    @Modifying
    @Query("delete from CookedDish dish where dish.state = com.sterul.opencookbookapiserver.entities.diary.DishState.COOKING "
            + "and dish.lastChange < :unchangedSince "
            + "and not exists (select line from DishIngredient line where line.dish = dish and line.lastChange >= :unchangedSince)")
    int deleteUnfinished(Instant unchangedSince);

    @Modifying
    @Query("delete from CookedDish dish where dish.owner = :owner and dish.recipe is null")
    void deleteAllWithoutRecipeOf(CookpalUser owner);
}
