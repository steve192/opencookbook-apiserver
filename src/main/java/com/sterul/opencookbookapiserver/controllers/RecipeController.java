package com.sterul.opencookbookapiserver.controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.requests.IngredientNeedRequest;
import com.sterul.opencookbookapiserver.controllers.requests.RecipeImportRequest;
import com.sterul.opencookbookapiserver.controllers.requests.RecipeNoteRequest;
import com.sterul.opencookbookapiserver.controllers.requests.RecipeRequest;
import com.sterul.opencookbookapiserver.controllers.responses.ImportHostsResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeDeletionImpactResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeImportResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.controllers.support.GroupsOfOldApps;
import com.sterul.opencookbookapiserver.controllers.support.RecipeResponses;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.RecipeImage;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimitTier;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimited;
import com.sterul.opencookbookapiserver.services.RecipeCopier;
import com.sterul.opencookbookapiserver.services.RecipeImportService;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/recipes")
@Tag(name = "Recipes", description = "Creating, chaning, deleting, importing recipes")
public class RecipeController extends BaseController {

    private final RecipeImportService recipeImportService;
    private final RecipeService recipeService;
    private final RecipeCopier recipeCopier;
    private final RecipeResponses recipeResponses;
    private final GroupsOfOldApps groupsOfOldApps;
    private final AuditContext audit;

    public RecipeController(RecipeImportService recipeImportService, RecipeService recipeService,
            RecipeCopier recipeCopier, RecipeResponses recipeResponses, GroupsOfOldApps groupsOfOldApps,
            AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.recipeImportService = recipeImportService;
        this.recipeService = recipeService;
        this.recipeCopier = recipeCopier;
        this.recipeResponses = recipeResponses;
        this.groupsOfOldApps = groupsOfOldApps;
        this.audit = audit;
    }

    @Operation(summary = "Every recipe you can read",
            description = "Your own and those of household members who share their cookbook, each with the ids of "
                    + "your households showing it.")
    @GetMapping("")
    public List<RecipeResponse> readableRecipes(Version client) {
        var reader = getLoggedInUser();
        return groupsOfOldApps.addTo(recipeResponses.inCookbookOf(recipeService.readableBy(reader), reader), reader,
                client);
    }

    @Operation(summary = "Create a new recipe", description = "Not existing ingredients will be created.")
    @Audited(AuditAction.RECIPE_CREATED)
    @PostMapping("")
    public RecipeResponse newRecipe(@RequestBody @Valid RecipeRequest recipeRequest, Version client) {
        audit.put(AuditDetail.INGREDIENT_ENTRY, recipeRequest.getIngredientEntry());
        var owner = getLoggedInUser();
        groupsOfOldApps.check(recipeRequest.getRecipeGroups(), owner, client);
        var newRecipe = requestToEntity(null, recipeRequest);
        newRecipe.setOwner(owner);
        if (newRecipe.getServings() <= 0) {
            newRecipe.setServings(1);
        }
        var created = recipeService.createNewRecipe(newRecipe);
        audit.target(created.getId());
        groupsOfOldApps.save(created, recipeRequest.getRecipeGroups(), client);
        return groupsOfOldApps.addTo(recipeResponses.forReader(created, owner), owner, client);
    }

    @Operation(summary = "Get a single recipe",
            description = "Your own, or one a household you are in makes readable.")
    @GetMapping("/{id}")
    public RecipeResponse single(@PathVariable Long id, Version client) {
        var reader = getLoggedInUser();
        return groupsOfOldApps.addTo(recipeResponses.forReader(recipeService.getRecipeFor(id, reader), reader),
                reader, client);
    }

    @Operation(summary = "Save a copy of a recipe into your own cookbook",
            description = "For a recipe a household makes readable. The copy is yours outright and "
                    + "survives the original being unshared or deleted.")
    @Audited(AuditAction.RECIPE_COPIED)
    @PostMapping("/{id}/import")
    @ResponseStatus(HttpStatus.CREATED)
    public RecipeResponse importRecipe(@PathVariable Long id) throws IOException {
        var importer = getLoggedInUser();
        var recipe = recipeService.getRecipeFor(id, importer);
        var copy = recipeCopier.copyTo(recipe, importer, recipe.getRecipeSource());
        audit.target(copy.getId());
        return recipeResponses.of(copy);
    }

    @Operation(summary = "Update an existing recipe")
    @Audited(AuditAction.RECIPE_UPDATED)
    @PutMapping("/{id}")
    public RecipeResponse updateRecipe(@PathVariable Long id, @RequestBody @Valid RecipeRequest recipeUpdate,
            Version client) {
        audit.put(AuditDetail.INGREDIENT_ENTRY, recipeUpdate.getIngredientEntry());
        var owner = getLoggedInUser();
        groupsOfOldApps.check(recipeUpdate.getRecipeGroups(), owner, client);
        var updated = recipeService.updateSingleRecipe(requestToEntity(id, recipeUpdate), owner);
        groupsOfOldApps.save(updated, recipeUpdate.getRecipeGroups(), client);
        return groupsOfOldApps.addTo(recipeResponses.forReader(updated, owner), owner, client);
    }

    @Operation(summary = "Save the note on a recipe",
            description = "On your own recipe, or one a household you are in makes readable: everybody who reads it "
                    + "shares the one note. A blank note removes it.")
    @Audited(AuditAction.RECIPE_NOTE_SAVED)
    @PutMapping("/{id}/note")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveNote(@PathVariable Long id, @RequestBody @Valid RecipeNoteRequest request) {
        recipeService.saveNote(id, request.note(), getLoggedInUser());
    }

    @Operation(summary = "What deleting this recipe would affect",
            description = "For the warning shown before deleting: how many households would lose "
                    + "it and how many planned meals would go with it.")
    @GetMapping("/{id}/impact")
    public RecipeDeletionImpactResponse deletionImpact(@PathVariable Long id) {
        return RecipeDeletionImpactResponse.fromResult(recipeService.impactOfDeleting(id, getLoggedInUser()));
    }

    @Operation(summary = "Delete a recipe", description = "Deleted recipes will automatically deleted from weekplan days. Also linked images will be automatically deleted")
    @Audited(AuditAction.RECIPE_DELETED)
    @DeleteMapping("/{id}")
    public void deleteRecipe(@PathVariable Long id) {
        recipeService.deleteRecipe(recipeService.getOwnRecipe(id, getLoggedInUser()));
    }

    @Operation(summary = "Import a recipe from a link or a text",
            description = "A recipe website is imported and saved. A text, or the caption of an Instagram post, "
                    + "is read into a draft that is not saved; its images may hold the post's photo.")
    @RateLimited(RateLimitTier.EXPENSIVE)
    @Audited(AuditAction.RECIPE_IMPORTED)
    @PostMapping("/import")
    public RecipeImportResponse importFromLinkOrText(@RequestBody @Valid RecipeImportRequest request) {
        var imported = recipeImportService.importRecipe(request.input(), getLoggedInUser());
        if (imported.saved()) {
            audit.target(imported.recipe().getId());
        }
        return new RecipeImportResponse(recipeResponses.of(imported.recipe()), imported.saved());
    }

    @Operation(summary = "Get a list of supported websites", description = "Additional websites are supported by a generic import. Quality can vary")
    @GetMapping("/import/available-hosts")
    public ImportHostsResponse getAvilableImportHosts() {
        return new ImportHostsResponse(recipeImportService.getAvailableImportHosts());
    }

    /** Builds unresolved references for {@link RecipeService}; lines are always new. */
    private Recipe requestToEntity(Long id, RecipeRequest recipe) {
        return Recipe.builder()
                .id(id)
                .title(recipe.getTitle())
                .images(recipe.getImages().stream()
                        .map(image -> RecipeImage.builder().uuid(image.getUuid()).build())
                        .collect(Collectors.toCollection(ArrayList::new)))
                .neededIngredients(recipe.getNeededIngredients().stream()
                        .filter(need -> !need.isEmpty())
                        .map(this::needToEntity)
                        .collect(Collectors.toCollection(ArrayList::new)))
                .preparationSteps(recipe.getPreparationSteps())
                .servings(recipe.getServings())
                .preparationTime(recipe.getPreparationTime())
                .totalTime(recipe.getTotalTime())
                .recipeType(recipe.getRecipeType())
                .mealTypes(new HashSet<>(recipe.getMealTypes()))
                .dishRole(recipe.getDishRole())
                .build();
    }

    /** The note tidied as the reader tidies one, so reading the line again finds nothing to change. */
    private IngredientNeed needToEntity(IngredientNeedRequest need) {
        var note = need.getNote() == null ? "" : IngredientNames.tidy(need.getNote());
        return IngredientNeed.detached(need.getAmount(), need.getUnit(), need.getIngredient().getName(), note);
    }

}
