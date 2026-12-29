package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.PlannedMeal;
import com.sterul.opencookbookapiserver.entities.ScopedEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.WeekplanService;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

/**
 * The dishes somebody can see, their own and their households', and whose a new one is. The plans are every one the
 * person can see, their own first.
 */
@Component
class HomeDishes {

    private static final int DISHES_LOOKED_AT = 20;

    private final CookedDishRepository dishes;
    private final RecipeService recipes;
    private final WeekplanService weekplan;
    private final CookbookAccess cookbookAccess;

    HomeDishes(CookedDishRepository dishes, RecipeService recipes, WeekplanService weekplan, CookbookAccess cookbookAccess) {
        this.dishes = dishes;
        this.recipes = recipes;
        this.weekplan = weekplan;
        this.cookbookAccess = cookbookAccess;
    }

    Optional<CookedDish> find(Long id, CookpalUser user, List<PlanScope> plans) {
        return dishes.findById(id).filter(dish -> isVisible(dish, user, plans));
    }

    CookedDish get(Long id, CookpalUser user, List<PlanScope> plans) {
        return find(id, user, plans).orElseThrow(ElementNotFound::new);
    }

    /** Held against others changing it at the same time, until the transaction ends. */
    CookedDish getForUpdate(Long id, CookpalUser user, List<PlanScope> plans) {
        return dishes.findForUpdateById(id).filter(dish -> isVisible(dish, user, plans)).orElseThrow(ElementNotFound::new);
    }

    /** The latest of that day as it is stored, or new and not stored yet. */
    CookedDish of(Recipe recipe, LocalDate cookedOn, CookpalUser user, List<PlanScope> plans) {
        return dishes.findOn(recipe, cookedOn, user, householdsOf(plans))
                .orElseGet(() -> notStored(recipe, cookedOn, plans));
    }

    CookedDish notStored(Recipe recipe, LocalDate cookedOn, List<PlanScope> plans) {
        var dish = new CookedDish();
        scopeFor(recipe, cookedOn, plans).assignTo(dish);
        dish.setRecipe(recipe);
        dish.setCookedOn(cookedOn);
        dish.setServings(plannedServings(recipe, cookedOn, plans));
        return dish;
    }

    /** Like {@link #of}, for storing it: two members at once would otherwise both store the first dish of the day. */
    CookedDish ofForUpdate(Long recipeId, LocalDate cookedOn, CookpalUser user, List<PlanScope> plans) {
        recipes.getRecipeFor(recipeId, user);
        return of(recipes.getRecipeForUpdate(recipeId), cookedOn, user, plans);
    }

    /** All of its recipe, the latest first and itself included; none without a recipe. */
    List<CookedDish> ofSameRecipe(CookedDish dish, CookpalUser user, List<PlanScope> plans) {
        return dish.getRecipe() == null ? List.of()
                : dishes.findOf(dish.getRecipe(), user, householdsOf(plans), Limit.of(DISHES_LOOKED_AT));
    }

    boolean isVisible(CookedDish dish, CookpalUser user, List<PlanScope> plans) {
        return isTheirs(dish, user, plans)
                && (dish.getRecipe() == null || recipes.findRecipeFor(dish.getRecipe().getId(), user).isPresent());
    }

    private static boolean isTheirs(ScopedEntity entity, CookpalUser user, List<PlanScope> plans) {
        return entity.getHousehold() == null
                ? entity.getOwner().getUserId().equals(user.getUserId())
                : householdsOf(plans).stream().anyMatch(household -> household.getId().equals(entity.getHousehold().getId()));
    }

    /** Whose plan has the meal, held against others starting its dish at the same time; everybody's at home without one. */
    PlanScope scopeForUpdateOf(String plannedMealId, CookpalUser user, List<PlanScope> plans) {
        return weekplan.getDayForUpdate(plannedMealId).filter(day -> isTheirs(day, user, plans)).map(PlanScope::of)
                .orElseGet(() -> homeOf(plans));
    }

    static List<Household> householdsOf(List<PlanScope> plans) {
        return plans.stream().map(PlanScope::household).filter(Objects::nonNull).toList();
    }

    /** What belongs to everybody at home where somebody shares one, and else to them alone. */
    static PlanScope homeOf(List<PlanScope> plans) {
        return plans.stream().filter(plan -> plan.household() != null).findFirst().orElseGet(plans::getFirst);
    }

    /** Whose dish it is: the plan's it was planned in, or else the first household's that can open the recipe. */
    private PlanScope scopeFor(Recipe recipe, LocalDate cookedOn, List<PlanScope> plans) {
        return plans.stream().filter(plan -> !plannedIn(plan, recipe, cookedOn).isEmpty()).findFirst()
                .or(() -> plans.stream().filter(plan -> plan.household() != null
                        && cookbookAccess.plannableOwnerIds(plan).contains(recipe.getOwner().getUserId())).findFirst())
                .orElseGet(plans::getFirst);
    }

    private int plannedServings(Recipe recipe, LocalDate cookedOn, List<PlanScope> plans) {
        return plans.stream().flatMap(plan -> plannedIn(plan, recipe, cookedOn).stream())
                .map(PlannedMeal::getServings).findFirst().orElse(recipe.writtenServings());
    }

    /** Leftovers were cooked on another day. */
    private List<PlannedMeal> plannedIn(PlanScope plan, Recipe recipe, LocalDate day) {
        return weekplan.getWeekplanDaysBetweenTime(day, day, plan).stream()
                .flatMap(planned -> planned.getMeals().stream())
                .filter(meal -> meal.getRecipe() != null && meal.getRecipe().getId().equals(recipe.getId())
                        && meal.getLeftoverOf() == null)
                .toList();
    }
}
