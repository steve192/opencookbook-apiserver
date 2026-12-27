package com.sterul.opencookbookapiserver.services.collections;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;

/** Collections filled by hand the way apps up to API level 5 know them: as groups a recipe names. */
@Service
@Transactional
public class RecipeGroupService {
    private final RecipeCollectionService collections;

    public RecipeGroupService(RecipeCollectionService collections) {
        this.collections = collections;
    }

    /** @param id null for one to create */
    public record Group(Long id, String title) {
    }

    @Transactional(readOnly = true)
    public List<RecipeCollection> groupsOf(CookpalUser owner) {
        return collections.ownedBy(owner).stream().filter(collection -> !collection.isAutomatic()).toList();
    }

    public RecipeCollection create(String title, CookpalUser owner) {
        return collections.create(new CollectionSettings(title, true, null, Set.of()), owner);
    }

    /** Puts the recipe into exactly these groups. */
    public void file(Long recipeId, List<Group> groups, CookpalUser owner) {
        var wanted = new HashSet<Long>();
        for (var group : groups) {
            wanted.add(group.id() == null ? create(group.title(), owner).getId() : group.id());
        }
        for (var id : wanted) {
            collections.changeRecipes(id, Set.of(recipeId), Set.of(), owner);
        }
        groupsOf(owner).stream()
                .filter(group -> group.getRecipeIds().contains(recipeId) && !wanted.contains(group.getId()))
                .forEach(group -> collections.changeRecipes(group.getId(), Set.of(), Set.of(recipeId), owner));
    }
}
