package com.sterul.opencookbookapiserver.services;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.RecipeImage;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.RecipeImageRepository;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

/**
 * Replaces a client's references by what the owner has: ingredients by name, images by id.
 * An image of somebody else is not found.
 */
@Component
public class RecipeReferenceResolver {

    private final IngredientService ingredientService;
    private final RecipeImageRepository recipeImageRepository;

    public RecipeReferenceResolver(IngredientService ingredientService,
            RecipeImageRepository recipeImageRepository) {
        this.ingredientService = ingredientService;
        this.recipeImageRepository = recipeImageRepository;
    }

    public void resolve(Recipe recipe, CookpalUser owner) {
        resolveIngredients(recipe, owner);
        recipe.setImages(resolveImages(recipe.getImages(), owner));
    }

    private void resolveIngredients(Recipe recipe, CookpalUser owner) {
        for (var need : recipe.getNeededIngredients()) {
            need.setIngredient(ingredientService.createOrGetIngredient(need.getIngredient(), owner));
        }
    }

    private List<RecipeImage> resolveImages(List<RecipeImage> images, CookpalUser owner) {
        var resolved = new ArrayList<RecipeImage>();
        for (var image : images) {
            resolved.add(recipeImageRepository.findByUuidAndOwner(image.getUuid(), owner)
                    .orElseThrow(ElementNotFound::new));
        }
        return resolved;
    }
}
