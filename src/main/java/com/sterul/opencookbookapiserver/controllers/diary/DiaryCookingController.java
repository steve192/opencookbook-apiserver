package com.sterul.opencookbookapiserver.controllers.diary;

import java.time.LocalDate;

import org.hibernate.validator.constraints.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DishChangeRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DishIngredientRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DishPotRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.NewDishRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.CookedDishResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.RecipeDishesResponse;
import com.sterul.opencookbookapiserver.controllers.support.PlanScopes;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.diary.CookingService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(DiaryPaths.BASE)
@Tag(name = "Food diary")
public class DiaryCookingController extends DiaryControllerBase {

    private final CookingService cooking;
    private final PlanScopes planScopes;
    private final AuditContext audit;

    public DiaryCookingController(CookingService cooking, PlanScopes planScopes, AuditContext audit,
            SignedInUserService signedInUser) {
        super(signedInUser);
        this.cooking = cooking;
        this.planScopes = planScopes;
        this.audit = audit;
    }

    @Operation(summary = "What is known before cooking a recipe",
            description = "Whether somebody at home is cooking it that day already, and what to remember from the last time.")
    @GetMapping("/recipes/{recipeId}/cooking")
    public RecipeDishesResponse getCooking(@PathVariable Long recipeId,
            @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate day) {
        var user = getDiaryKeeper();
        return RecipeDishesResponse.of(cooking.ofRecipe(recipeId, day, user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Start tracking what goes into a dish",
            description = "With a recipe's ingredients, or without a recipe and empty. Gives back the dish somebody at home "
                    + "started that day already.")
    @Audited(AuditAction.DIARY_COOKING_STARTED)
    @PostMapping("/dishes")
    public CookedDishResponse start(@Valid @RequestBody NewDishRequest request) {
        var user = getDiaryKeeper();
        var started = CookedDishResponse.of(cooking.start(request.toNewDish(), user, planScopes.allVisibleTo(user)));
        audit.target(started.id());
        return started;
    }

    @Operation(summary = "What went into a dish so far")
    @GetMapping("/dishes/{dishId}")
    public CookedDishResponse get(@PathVariable Long dishId) {
        var user = getDiaryKeeper();
        return CookedDishResponse.of(cooking.get(dishId, user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Change a dish, but not its ingredients", description = "What is left out stays as it is.")
    @Audited(AuditAction.DIARY_COOKING_CHANGED)
    @PutMapping("/dishes/{dishId}")
    public CookedDishResponse change(@PathVariable Long dishId, @Valid @RequestBody DishChangeRequest request) {
        var user = getDiaryKeeper();
        return CookedDishResponse.of(cooking.change(dishId, request.toChange(), user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Say which pot a dish is cooked in")
    @Audited(AuditAction.DIARY_COOKING_CHANGED)
    @PutMapping("/dishes/{dishId}/pot")
    public CookedDishResponse changePot(@PathVariable Long dishId, @RequestBody DishPotRequest request) {
        var user = getDiaryKeeper();
        return CookedDishResponse.of(cooking.changePot(dishId, request.potId(), user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Delete a dish", description = "Diary entries of it stay.")
    @Audited(AuditAction.DIARY_COOKING_DELETED)
    @DeleteMapping("/dishes/{dishId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long dishId) {
        var user = getDiaryKeeper();
        cooking.delete(dishId, user, planScopes.allVisibleTo(user));
    }

    @Operation(summary = "Add an ingredient or say what was used instead",
            description = "The app chooses the id of what it adds, so sending it again is harmless.")
    @Audited(AuditAction.DIARY_COOKING_INGREDIENT_SAVED)
    @PutMapping("/dishes/{dishId}/ingredients/{ingredientId}")
    public CookedDishResponse putIngredient(@PathVariable Long dishId, @PathVariable @UUID String ingredientId,
            @Valid @RequestBody DishIngredientRequest request, Version client) {
        var user = getDiaryKeeper();
        return CookedDishResponse.of(cooking.putIngredient(dishId, ingredientId,
                request.toChange(ApiLevel.atMost(client, ApiLevel.L10)), user,
                planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Remove an ingredient that was added", description = "One of the recipe is left out instead.")
    @Audited(AuditAction.DIARY_COOKING_INGREDIENT_REMOVED)
    @DeleteMapping("/dishes/{dishId}/ingredients/{ingredientId}")
    public CookedDishResponse removeIngredient(@PathVariable Long dishId, @PathVariable @UUID String ingredientId) {
        var user = getDiaryKeeper();
        return CookedDishResponse.of(cooking.removeIngredient(dishId, ingredientId, user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Make a recipe of a dish cooked without one", description = "Only the first time, and it is yours.")
    @Audited(AuditAction.DIARY_COOKING_KEPT_AS_RECIPE)
    @PostMapping("/dishes/{dishId}/recipe")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void keepAsRecipe(@PathVariable Long dishId) {
        var user = getDiaryKeeper();
        cooking.keepAsRecipe(dishId, user, planScopes.allVisibleTo(user));
    }
}
