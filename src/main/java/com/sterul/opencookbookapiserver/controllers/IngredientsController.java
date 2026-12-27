package com.sterul.opencookbookapiserver.controllers;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.requests.IngredientRequest;
import com.sterul.opencookbookapiserver.controllers.responses.IngredientNamesResponse;
import com.sterul.opencookbookapiserver.controllers.responses.IngredientResponse;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.services.IngredientService;
import com.sterul.opencookbookapiserver.services.ingredients.OtherIngredientNames;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.languages.UserLanguages;
import com.sterul.opencookbookapiserver.services.catalogue.linking.CatalogueSearchService;
import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/ingredients")
@Tag(name = "Ingredients", description = "Ingredients used in recipes")
public class IngredientsController extends BaseController {

    private final IngredientService ingredientService;
    private final CatalogueSearchService catalogueSearch;
    private final UserLanguages languages;
    private final OtherIngredientNames otherNames;
    private final AuditContext audit;

    public IngredientsController(IngredientService ingredientService, CatalogueSearchService catalogueSearch,
            UserLanguages languages, OtherIngredientNames otherNames, SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.ingredientService = ingredientService;
        this.catalogueSearch = catalogueSearch;
        this.languages = languages;
        this.otherNames = otherNames;
        this.audit = audit;
    }

    @Operation(summary = "The logged in user's ingredients, and names to suggest",
            description = "The catalogue's names in the user's language follow, without ids: "
                    + "a recipe saved with one of them creates the user's own ingredient of that name.")
    @GetMapping("")
    public List<IngredientResponse> all() {
        var user = getLoggedInUser();
        var own = ingredientService.getIngredientsOfUser(user).stream().map(this::entityToResponse).toList();
        var ownNames = own.stream().map(ingredient -> ingredient.getName().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        var suggestions = catalogueSearch.names(languages.forUser(user).getLanguage()).stream()
                .filter(name -> !ownNames.contains(name.toLowerCase(Locale.ROOT)))
                .map(name -> IngredientResponse.builder().name(name).build());
        return Stream.concat(own.stream(), suggestions).toList();
    }

    @Operation(summary = "Other names of the ingredients in every cookbook you can read",
            description = "In your language, so a search for one name finds recipes using another.")
    @GetMapping("/other-names")
    public List<IngredientNamesResponse> otherNames() {
        return otherNames.readableBy(getLoggedInUser()).stream()
                .map(food -> new IngredientNamesResponse(food.ingredientIds(), food.names()))
                .toList();
    }

    @Operation(summary = "Get a single ingredient")
    @GetMapping("/{id}")
    public IngredientResponse single(@PathVariable Long id) {
        return entityToResponse(ingredientService.getOwnIngredient(id, getLoggedInUser()));
    }

    @Operation(summary = "Create an ingredient", description = "If an ingredient with the same name exists, the existing ingredient will be returned")
    @Audited(AuditAction.INGREDIENT_CREATED)
    @PostMapping("")
    public IngredientResponse create(@RequestBody IngredientRequest newIngredient) {
        var ingredient = ingredientService.createOrGetIngredient(requestToEntity(newIngredient), getLoggedInUser());
        audit.target(ingredient.getId());
        return entityToResponse(ingredient);
    }

    private Ingredient requestToEntity(IngredientRequest ingredientRequest) {
        return Ingredient.builder()
                .name(ingredientRequest.getName())
                .build();
    }

    private IngredientResponse entityToResponse(Ingredient ingredient) {
        return IngredientResponse.builder()
                .id(ingredient.getId())
                .name(ingredient.getName())
                .build();
    }

}
