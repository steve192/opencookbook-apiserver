package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CookedDishRepository;
import com.sterul.opencookbookapiserver.repositories.SqlLike;
import com.sterul.opencookbookapiserver.services.CookedRecipeService;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;

/** What was cooked at home before, for somebody eating the rest of it later or entering a day afterwards. */
@Service
@Transactional(readOnly = true)
public class EarlierDishService {

    private static final Limit MOST_FOUND = Limit.of(50);

    private final CookedDishRepository dishes;
    private final CookedRecipeService cookedRecipes;
    private final CookbookAccess cookbookAccess;
    private final DishContents contents;

    public EarlierDishService(CookedDishRepository dishes, CookedRecipeService cookedRecipes, CookbookAccess cookbookAccess,
            DishContents contents) {
        this.dishes = dishes;
        this.cookedRecipes = cookedRecipes;
        this.cookbookAccess = cookbookAccess;
        this.contents = contents;
    }

    /**
     * @param dish   null for a recipe somebody only marked as cooked
     * @param recipe null for a dish without one
     * @param food   for a picture of a dish without a recipe; null where no food is known
     */
    public record EarlierDish(CookedDish dish, Recipe recipe, LocalDate cookedOn, CatalogueFood food) {
    }

    /** The recipe tells them apart, and the dish where there is none. */
    private record Source(Long recipeId, Long dishId, LocalDate cookedOn) {

        static Source of(EarlierDish earlier) {
            return earlier.recipe() == null ? new Source(null, earlier.dish().getId(), earlier.cookedOn())
                    : new Source(earlier.recipe().getId(), null, earlier.cookedOn());
        }
    }

    /**
     * The latest first.
     *
     * @param text  part of the name; empty for all
     * @param plans every plan the person can see, their own first
     */
    public List<EarlierDish> before(LocalDate day, String text, CookpalUser user, List<PlanScope> plans) {
        var pattern = SqlLike.literally(text.strip());
        var cooked = dishes.findNamedBefore(day, pattern, user, HomeDishes.householdsOf(plans),
                cookbookAccess.visibleOwnerIds(user), MOST_FOUND).stream()
                .map(dish -> new EarlierDish(dish, dish.getRecipe(), dish.getCookedOn(), contents.mainFood(dish).orElse(null)));
        var marked = cookedRecipes.cookedBefore(day, pattern, user, MOST_FOUND).stream()
                .map(recipe -> new EarlierDish(null, recipe.recipe(), recipe.day(), null));
        var seen = new HashSet<Source>();
        return Stream.concat(cooked, marked).filter(earlier -> seen.add(Source.of(earlier)))
                .sorted(Comparator.comparing(EarlierDish::cookedOn).reversed()).limit(MOST_FOUND.max()).toList();
    }
}
