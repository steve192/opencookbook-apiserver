package com.sterul.opencookbookapiserver.controllers.diary;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.diary.requests.DishRequest;
import com.sterul.opencookbookapiserver.controllers.diary.requests.PlatesRequest;
import com.sterul.opencookbookapiserver.controllers.diary.responses.DishResponse;
import com.sterul.opencookbookapiserver.controllers.diary.responses.OpenDishResponse;
import com.sterul.opencookbookapiserver.controllers.support.PlanScopes;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.diary.DishService;
import com.sterul.opencookbookapiserver.services.diary.OpenDishService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(DiaryPaths.BASE)
@Tag(name = "Food diary")
public class DiaryDishController extends DiaryControllerBase {

    private final DishService dishes;
    private final OpenDishService openDishes;
    private final PlanScopes planScopes;

    public DiaryDishController(DishService dishes, OpenDishService openDishes, PlanScopes planScopes,
            SignedInUserService signedInUser) {
        super(signedInUser);
        this.dishes = dishes;
        this.openDishes = openDishes;
        this.planScopes = planScopes;
    }

    @Operation(summary = "What there is to add on a day",
            description = "Planned for you or your household, cooked by one of you, or already on your plate. "
                    + "Meals you added are still in it.")
    @GetMapping("/dishes")
    public List<OpenDishResponse> getOpen(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate day) {
        var user = getDiaryKeeper();
        return openDishes.openOn(day, user, planScopes.allVisibleTo(user)).stream().map(OpenDishResponse::of).toList();
    }

    @Operation(summary = "A recipe as it was cooked on a day, with what is known about its weight")
    @GetMapping("/recipes/{recipeId}/dishes/{cookedOn}")
    public DishResponse getDish(@PathVariable Long recipeId, @PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate cookedOn) {
        var user = getDiaryKeeper();
        return DishResponse.of(dishes.view(recipeId, cookedOn, user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Say how heavy a dish is", description = "For the whole household.")
    @Audited(AuditAction.DIARY_DISH_SAVED)
    @PutMapping("/recipes/{recipeId}/dishes/{cookedOn}")
    public DishResponse saveDish(@PathVariable Long recipeId, @PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate cookedOn,
            @Valid @RequestBody DishRequest request) {
        var user = getDiaryKeeper();
        return DishResponse.of(dishes.weigh(recipeId, cookedOn, request.servings(), request.weighedPots(),
                user, planScopes.allVisibleTo(user)));
    }

    @Operation(summary = "Say what is on the others' plates",
            description = "A plate waits for its eater and never adds itself to their diary; an empty one takes it back.")
    @Audited(AuditAction.DIARY_PLATES_SERVED)
    @PutMapping("/recipes/{recipeId}/dishes/{cookedOn}/plates")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void servePlates(@PathVariable Long recipeId, @PathVariable @DateTimeFormat(iso = ISO.DATE) LocalDate cookedOn,
            @Valid @RequestBody PlatesRequest request) {
        var user = getDiaryKeeper();
        dishes.serve(recipeId, cookedOn, request.servedOn(), request.servedPlates(), user, planScopes.allVisibleTo(user));
    }
}
