package com.sterul.opencookbookapiserver.controllers.collections;

import java.util.List;

import org.springframework.http.HttpStatus;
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
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.collections.RecipeCollectionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/recipe-collections")
@Tag(name = "Recipe collections", description = "Recipes put together by hand, or by a rule")
public class RecipeCollectionController extends BaseController {

    private final RecipeCollectionService collections;
    private final AuditContext audit;

    public RecipeCollectionController(RecipeCollectionService collections, SignedInUserService signedInUser,
            AuditContext audit) {
        super(signedInUser);
        this.collections = collections;
        this.audit = audit;
    }

    public record CreatedResponse(Long id) {
    }

    @Operation(summary = "Your collections and those of household members",
            description = "Of others, those of members sharing their cookbook, unless they hid the collection. The "
                    + "recipes of a collection with a rule are worked out by the app.")
    @GetMapping
    public List<RecipeCollectionResponse> getAll() {
        var reader = getLoggedInUser();
        return collections.readableBy(reader).stream()
                .map(readable -> RecipeCollectionResponse.of(readable, reader))
                .toList();
    }

    @Operation(summary = "Create a collection")
    @Audited(AuditAction.RECIPE_COLLECTION_CREATED)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedResponse create(@Valid @RequestBody RecipeCollectionRequest request) {
        var created = collections.create(request.toSettings(), getLoggedInUser());
        audit.target(created.getId());
        return new CreatedResponse(created.getId());
    }

    @Operation(summary = "Change a collection", description = "Not its recipes, nor whether a rule fills it.")
    @Audited(AuditAction.RECIPE_COLLECTION_UPDATED)
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@PathVariable Long id, @Valid @RequestBody RecipeCollectionRequest request) {
        collections.change(id, request.toSettings(), getLoggedInUser());
    }

    @Operation(summary = "Put recipes into a collection and take some out",
            description = "Any recipe you can read. Only in a collection filled by hand.")
    @Audited(AuditAction.RECIPE_COLLECTION_RECIPES_CHANGED)
    @PostMapping("/{id}/recipes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeRecipes(@PathVariable Long id, @Valid @RequestBody RecipeCollectionRecipesRequest request) {
        collections.changeRecipes(id, request.added(), request.removed(), getLoggedInUser());
    }

    @Operation(summary = "Delete a collection", description = "Its recipes stay.")
    @Audited(AuditAction.RECIPE_COLLECTION_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        collections.delete(id, getLoggedInUser());
    }
}
