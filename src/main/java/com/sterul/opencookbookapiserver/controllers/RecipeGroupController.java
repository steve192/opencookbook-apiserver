package com.sterul.opencookbookapiserver.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.requests.RecipeGroupRequest;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeGroupResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.collections.RecipeCollectionService;
import com.sterul.opencookbookapiserver.services.collections.RecipeGroupService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/** Only for apps up to API level 5; goes when that level does. */
@RestController
@RequestMapping("/api/v1/recipe-groups")
@Tag(name = "Recipe groups", description = "Collections filled by hand, for older apps")
public class RecipeGroupController extends BaseController {

    private final RecipeGroupService groups;
    private final RecipeCollectionService collections;
    private final AuditContext audit;

    public RecipeGroupController(RecipeGroupService groups, RecipeCollectionService collections,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.groups = groups;
        this.collections = collections;
        this.audit = audit;
    }

    @Operation(summary = "Get all recipe groups")
    @GetMapping("")
    public List<RecipeGroupResponse> getAll() {
        return groups.groupsOf(getLoggedInUser()).stream().map(RecipeGroupController::toResponse).toList();
    }

    @Operation(summary = "Create a recipe group")
    @Audited(AuditAction.RECIPE_COLLECTION_CREATED)
    @PostMapping("")
    public RecipeGroupResponse create(@Valid @RequestBody RecipeGroupRequest group) {
        var created = groups.create(group.getTitle(), getLoggedInUser());
        audit.target(created.getId());
        return toResponse(created);
    }

    @Operation(summary = "Rename a recipe group")
    @Audited(AuditAction.RECIPE_COLLECTION_UPDATED)
    @PutMapping("/{id}")
    public RecipeGroupResponse rename(@PathVariable Long id, @Valid @RequestBody RecipeGroupRequest group) {
        return toResponse(collections.rename(id, group.getTitle(), getLoggedInUser()));
    }

    @Operation(summary = "Delete a recipe group", description = "Its recipes stay.")
    @Audited(AuditAction.RECIPE_COLLECTION_DELETED)
    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        collections.delete(id, getLoggedInUser());
    }

    private static RecipeGroupResponse toResponse(RecipeCollection collection) {
        return new RecipeGroupResponse(collection.getId(), collection.getTitle());
    }
}
