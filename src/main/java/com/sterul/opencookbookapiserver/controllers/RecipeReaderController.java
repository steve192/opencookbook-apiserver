package com.sterul.opencookbookapiserver.controllers;

import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.CookedRecipeService;
import com.sterul.opencookbookapiserver.services.FavouriteRecipeService;
import com.sterul.opencookbookapiserver.services.SignedInUserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/recipes/{id}")
@ResponseStatus(HttpStatus.NO_CONTENT)
@Tag(name = "Recipes", description = "What a reader does with a recipe, their own or a household member's")
public class RecipeReaderController extends BaseController {

    private final FavouriteRecipeService favourites;
    private final CookedRecipeService cookedRecipes;

    public RecipeReaderController(FavouriteRecipeService favourites, CookedRecipeService cookedRecipes,
            SignedInUserService signedInUser) {
        super(signedInUser);
        this.favourites = favourites;
        this.cookedRecipes = cookedRecipes;
    }

    @Operation(summary = "Make a recipe a favourite", description = "Only yours; household members keep their own.")
    @Audited(AuditAction.RECIPE_FAVOURITE_ADDED)
    @PutMapping("/favourite")
    public void addFavourite(@PathVariable Long id) {
        favourites.add(id, getLoggedInUser());
    }

    @Operation(summary = "Take a recipe off your favourites")
    @Audited(AuditAction.RECIPE_FAVOURITE_REMOVED)
    @DeleteMapping("/favourite")
    public void removeFavourite(@PathVariable Long id) {
        favourites.remove(id, getLoggedInUser());
    }

    @Operation(summary = "Note that you cooked a recipe on a day",
            description = "Counts for household members too, where both sides share their cooking.")
    @Audited(AuditAction.RECIPE_COOKED_ADDED)
    @PutMapping("/cooked/{day}")
    public void addCooked(@PathVariable Long id, @PathVariable LocalDate day) {
        cookedRecipes.add(id, day, getLoggedInUser());
    }

    @Operation(summary = "Take back that you cooked a recipe on a day")
    @Audited(AuditAction.RECIPE_COOKED_REMOVED)
    @DeleteMapping("/cooked/{day}")
    public void removeCooked(@PathVariable Long id, @PathVariable LocalDate day) {
        cookedRecipes.remove(id, day, getLoggedInUser());
    }
}
