package com.sterul.opencookbookapiserver.controllers.support;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.web.accept.SemanticApiVersionParser.Version;

import com.sterul.opencookbookapiserver.controllers.requests.RecipeGroupRequest;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeGroupResponse;
import com.sterul.opencookbookapiserver.controllers.responses.RecipeResponse;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.services.collections.RecipeCollectionService;
import com.sterul.opencookbookapiserver.services.collections.RecipeGroupService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/** Apps up to level 5 read and write collections as the groups of a recipe. */
@Component
public class GroupsOfOldApps {
    private final RecipeCollectionService collections;
    private final RecipeGroupService groups;

    public GroupsOfOldApps(RecipeCollectionService collections, RecipeGroupService groups) {
        this.collections = collections;
        this.groups = groups;
    }

    public RecipeResponse addTo(RecipeResponse recipe, CookpalUser reader, Version client) {
        return addTo(List.of(recipe), reader, client).getFirst();
    }

    public List<RecipeResponse> addTo(List<RecipeResponse> recipes, CookpalUser reader, Version client) {
        if (!ApiLevel.atMost(client, ApiLevel.L5)) {
            return recipes;
        }
        var readable = collections.readableBy(reader).stream()
                .filter(shown -> !shown.collection().isAutomatic()).toList();
        for (var recipe : recipes) {
            // An app sends back the groups of a recipe it saves, so these have to be the recipe owner's.
            recipe.setRecipeGroups(readable.stream()
                    .filter(shown -> shown.recipeIds().contains(recipe.getId())
                            && shown.collection().isOwnedBy(reader) == recipe.getMine())
                    .map(shown -> new RecipeGroupResponse(shown.collection().getId(), shown.collection().getTitle()))
                    .toList());
        }
        return recipes;
    }

    /** To be called before saving the recipe, so that a refusal leaves nothing behind. */
    public void check(List<RecipeGroupRequest> sent, CookpalUser owner, Version client) {
        if (ApiLevel.atMost(client, ApiLevel.L5)) {
            collections.requireFilledByHand(
                    sent.stream().map(RecipeGroupRequest::getId).filter(Objects::nonNull).toList(), owner);
        }
    }

    public void save(Recipe recipe, List<RecipeGroupRequest> sent, Version client) {
        if (ApiLevel.atMost(client, ApiLevel.L5)) {
            groups.file(recipe.getId(), sent.stream()
                    .map(group -> new RecipeGroupService.Group(group.getId(), group.getTitle())).toList(),
                    recipe.getOwner());
        }
    }
}
