package com.sterul.opencookbookapiserver.repositories;

import com.sterul.opencookbookapiserver.entities.WeekplanDay;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.PlanScope;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WeekplanDayRepository extends JpaRepository<WeekplanDay, Long> {

    default List<WeekplanDay> findInRange(LocalDate from, LocalDate to, PlanScope scope) {
        return findAllByPlanDateBetweenAndOwnerAndHousehold(from, to, scope.owner(), scope.household());
    }

    default WeekplanDay findSingleDay(LocalDate day, PlanScope scope) {
        return findSingleByPlanDateAndOwnerAndHousehold(day, scope.owner(), scope.household());
    }

    /** Days of a plan holding a meal from a cookbook other than these, for the access cleanup. */
    default List<WeekplanDay> findPlanningRecipesOutside(PlanScope scope, Collection<Long> ownerIds) {
        return findDistinctByOwnerAndHouseholdAndRecipes_Recipe_Owner_UserIdNotIn(scope.owner(),
                scope.household(), ownerIds);
    }

    List<WeekplanDay> findAllByPlanDateBetweenAndOwnerAndHousehold(LocalDate dayStart, LocalDate dayEnd,
            CookpalUser owner, Household household);

    WeekplanDay findSingleByPlanDateAndOwnerAndHousehold(LocalDate day, CookpalUser owner, Household household);

    List<WeekplanDay> findDistinctByOwnerAndHouseholdAndRecipes_Recipe_Owner_UserIdNotIn(CookpalUser owner,
            Household household, Collection<Long> ownerIds);

    List<WeekplanDay> findAllByRecipes_Recipe_Id(Long recipeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select day from WeekplanDay day join day.recipes meal where meal.id = :mealId")
    Optional<WeekplanDay> findForUpdateByMeal(String mealId);

    List<WeekplanDay> findAllByOwner(CookpalUser owner);

    List<WeekplanDay> findAllByHouseholdId(String householdId);

    /** How often a recipe is planned, in any plan. */
    @Query("select count(day) from WeekplanDay day join day.recipes planned where planned.recipe.id = :recipeId")
    long countPlannedUses(@Param("recipeId") Long recipeId);

    /** Per plan with a meal in it: what it holds over all its days. */
    @Query(value = "select day.owner_user_id as userId, day.household_id as householdId, "
            + "count(distinct day.id) as plannedDays, "
            + "count(*) filter (where not meal.is_simple_recipe and meal.leftover_of is null) as recipeMeals, "
            + "count(*) filter (where meal.is_simple_recipe) as quickMeals, "
            + "count(*) filter (where meal.leftover_of is not null) as leftoverMeals, "
            + "min(day.plan_date) as firstDate, max(day.plan_date) as lastDate, max(day.last_change) as lastChange "
            + "from weekplan_day day join weekplan_day_recipe meal on meal.weekplan_day_id = day.id "
            + "group by day.owner_user_id, day.household_id", nativeQuery = true)
    List<PlanFigures> findPlanFigures();

    interface PlanFigures {

        Long getUserId();

        String getHouseholdId();

        long getPlannedDays();

        long getRecipeMeals();

        long getQuickMeals();

        long getLeftoverMeals();

        LocalDate getFirstDate();

        LocalDate getLastDate();

        Instant getLastChange();
    }
}
