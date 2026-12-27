package com.sterul.opencookbookapiserver.services.collections;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.recipe.CollectionFilter;
import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;
import com.sterul.opencookbookapiserver.repositories.RecipeCollectionRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeCollectionRepository.CollectionFigures;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;
import com.sterul.opencookbookapiserver.services.insights.Count;

/** How collections are used, for administrators: state from the collections, behavior from the audit log. */
@Service
@Transactional(readOnly = true)
public class CollectionInsights {

    private static final Set<AuditAction> CHANGES = Set.of(AuditAction.RECIPE_COLLECTION_CREATED,
            AuditAction.RECIPE_COLLECTION_UPDATED, AuditAction.RECIPE_COLLECTION_RECIPES_CHANGED,
            AuditAction.RECIPE_COLLECTION_DELETED);

    private final RecipeCollectionRepository collections;
    private final AuditStatistics auditLog;

    public CollectionInsights(RecipeCollectionRepository collections, AuditStatistics auditLog) {
        this.collections = collections;
        this.auditLog = auditLog;
    }

    /**
     * @param recipes null for an automatic one: the app works out what is in it
     * @param filters empty for one filled by hand
     */
    public record CollectionUse(RecipeCollection collection, Long recipes, boolean hiddenInAHousehold,
            List<CollectionFilter> filters) {

        private static CollectionUse of(CollectionFigures figures) {
            var collection = figures.getCollection();
            return new CollectionUse(collection, collection.isAutomatic() ? null : figures.getRecipes(),
                    figures.getHiddenIn() > 0,
                    collection.isAutomatic() ? collection.getRule().filters() : List.of());
        }

        private boolean isEmpty() {
            return recipes != null && recipes == 0;
        }
    }

    /**
     * Behavior is recent, state is now.
     *
     * @param recipesInCollections recipes put in at least one
     * @param filters              how many automatic collections use each
     */
    public record Overview(long filledByHand, long automatic, long people, long recipesInCollections, long empty,
            long onStartPage, long hiddenInAHousehold, List<Count> filters, long peopleChanging, long created,
            long recipeChanges, long settingsChanges, long deleted) {
    }

    public List<CollectionUse> collections() {
        return collections.findFigures().stream().map(CollectionUse::of).toList();
    }

    public Overview overview() {
        var all = collections();
        var automatic = count(all, use -> use.collection().isAutomatic());
        return new Overview(
                all.size() - automatic,
                automatic,
                all.stream().map(use -> use.collection().getOwner().getUserId()).distinct().count(),
                collections.countRecipesInCollections(),
                count(all, CollectionUse::isEmpty),
                count(all, use -> use.collection().isOnStartPage()),
                count(all, CollectionUse::hiddenInAHousehold),
                Arrays.stream(CollectionFilter.values())
                        .map(filter -> new Count(filter.name(), count(all, use -> use.filters().contains(filter))))
                        .toList(),
                auditLog.people(CHANGES),
                succeeded(AuditAction.RECIPE_COLLECTION_CREATED),
                succeeded(AuditAction.RECIPE_COLLECTION_RECIPES_CHANGED),
                succeeded(AuditAction.RECIPE_COLLECTION_UPDATED),
                succeeded(AuditAction.RECIPE_COLLECTION_DELETED));
    }

    private long succeeded(AuditAction action) {
        return auditLog.succeeded(Set.of(action));
    }

    private static long count(List<CollectionUse> all, Predicate<CollectionUse> counted) {
        return all.stream().filter(counted).count();
    }
}
