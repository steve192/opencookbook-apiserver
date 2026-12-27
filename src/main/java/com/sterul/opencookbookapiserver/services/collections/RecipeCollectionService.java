package com.sterul.opencookbookapiserver.services.collections;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.recipe.RecipeCollection;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.repositories.RecipeCollectionRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.projections.RecipeInCollection;
import com.sterul.opencookbookapiserver.services.access.CookbookAccess;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

import lombok.extern.slf4j.Slf4j;

/** Collections are changed by their owner only, and read by the households their owner's cookbook is shown in. */
@Service
@Slf4j
@Transactional
public class RecipeCollectionService {
    private final RecipeCollectionRepository collections;
    private final RecipeRepository recipes;
    private final CookbookAccess cookbookAccess;
    private final Clock clock;

    public RecipeCollectionService(RecipeCollectionRepository collections, RecipeRepository recipes,
            CookbookAccess cookbookAccess, Clock clock) {
        this.collections = collections;
        this.recipes = recipes;
        this.cookbookAccess = cookbookAccess;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ReadableCollection> readableBy(CookpalUser viewer) {
        var cookbooks = cookbookAccess.readableCookbooks(viewer);
        var readableRecipeIds = recipes.findIdsByOwners(cookbooks.ownerIds());
        var readable = collections.findByOwnerUserIdInOrderById(cookbooks.ownerIds()).stream()
                .map(collection -> new ReadableCollection(collection,
                        without(collection.getRecipeIds(), id -> !readableRecipeIds.contains(id)),
                        without(cookbooks.householdsShowing(collection.getOwner().getUserId()),
                                collection.getHiddenInHouseholdIds()::contains)))
                .filter(shown -> shown.collection().isOwnedBy(viewer) || !shown.householdIds().isEmpty())
                .toList();
        var readableIds = readable.stream().map(shown -> shown.collection().getId()).collect(Collectors.toSet());
        // One filled from a hidden collection would look empty to the others.
        return readable.stream().filter(shown -> shown.collection().isOwnedBy(viewer)
                || !shown.collection().isAutomatic()
                || readableIds.containsAll(shown.collection().getRule().collectionIds())).toList();
    }

    public RecipeCollection create(CollectionSettings settings, CookpalUser owner) {
        log.info("User {} is creating a collection", owner.getUserId());
        var collection = RecipeCollection.builder().owner(owner).build();
        apply(settings, collection);
        return collections.save(collection);
    }

    public RecipeCollection change(Long id, CollectionSettings settings, CookpalUser owner) {
        var collection = own(id, owner);
        if (collection.isAutomatic() != (settings.rule() != null)) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "A collection keeps how it is filled");
        }
        apply(settings, collection);
        touch(collection);
        return collections.save(collection);
    }

    public RecipeCollection rename(Long id, String title, CookpalUser owner) {
        var collection = own(id, owner);
        collection.setTitle(title.strip());
        return collections.save(collection);
    }

    /** Recipes to add that the owner cannot read are left out. */
    public RecipeCollection changeRecipes(Long id, Set<Long> added, Set<Long> removed, CookpalUser owner) {
        var collection = own(id, owner);
        if (collection.isAutomatic()) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "A collection with a rule fills itself");
        }
        var gained = collection.getRecipeIds().addAll(readableOf(added, owner));
        var lost = collection.getRecipeIds().removeAll(removed);
        if (gained || lost) {
            touch(collection);
        }
        return collections.save(collection);
    }

    /** Its recipes stay. */
    public void delete(Long id, CookpalUser owner) {
        var deleted = own(id, owner);
        log.info("User {} is deleting collection {}", owner.getUserId(), id);
        ownedBy(owner).stream()
                .filter(collection -> collection.isAutomatic() && collection.getRule().collectionIds().contains(id))
                .forEach(collection -> forget(deleted, collection));
        collections.delete(deleted);
    }

    public void deleteAllOf(CookpalUser owner) {
        collections.deleteAllByOwner(owner);
    }

    @Transactional(readOnly = true)
    public List<RecipeCollection> ownedBy(CookpalUser owner) {
        return collections.findByOwnerUserIdInOrderById(Set.of(owner.getUserId()));
    }

    /** By recipe id, the collections filled by hand it is in, whoever they belong to. */
    @Transactional(readOnly = true)
    public Map<Long, Set<Long>> idsByRecipe(Collection<Long> recipeIds) {
        return collections.findCollectionsOf(recipeIds).stream().collect(Collectors.groupingBy(
                RecipeInCollection::recipeId,
                Collectors.mapping(RecipeInCollection::collectionId, Collectors.toSet())));
    }

    /** As {@link #idsByRecipe}, with their titles. */
    @Transactional(readOnly = true)
    public Map<Long, List<String>> titlesByRecipe(Collection<Long> recipeIds) {
        return collections.findCollectionsOf(recipeIds).stream().collect(Collectors.groupingBy(
                RecipeInCollection::recipeId,
                Collectors.mapping(RecipeInCollection::collectionTitle, Collectors.toList())));
    }

    /** Not found also for one that fills itself. */
    @Transactional(readOnly = true)
    public void requireFilledByHand(Collection<Long> ids, CookpalUser owner) {
        if (ids.isEmpty()) {
            return;
        }
        var filledByHand = ownedBy(owner).stream().filter(collection -> !collection.isAutomatic())
                .map(RecipeCollection::getId).collect(Collectors.toSet());
        if (!filledByHand.containsAll(ids)) {
            throw new ElementNotFound();
        }
    }

    private RecipeCollection own(Long id, CookpalUser owner) {
        return collections.findByIdAndOwner(id, owner).orElseThrow(ElementNotFound::new);
    }

    /** Auditing does not notice a change of its recipes or households alone. */
    private void touch(RecipeCollection collection) {
        collection.setLastChange(clock.instant());
    }

    /** A rule left with nothing would let every recipe in, so one made of the deleted collection alone stays. */
    private static void forget(RecipeCollection deleted, RecipeCollection automatic) {
        var rule = automatic.getRule().withoutCollection(deleted.getId());
        if (!rule.isEmpty()) {
            automatic.setRule(rule);
        }
    }

    private void apply(CollectionSettings settings, RecipeCollection collection) {
        if (settings.rule() != null) {
            requireFilledByHand(settings.rule().collectionIds(), collection.getOwner());
        }
        collection.setTitle(settings.title().strip());
        collection.setOnStartPage(settings.onStartPage());
        collection.setRule(settings.rule());
        // The app only knows the households showing the owner's cookbook; what was hidden in another one stays so.
        var owner = collection.getOwner();
        var offered = cookbookAccess.readableCookbooks(owner).householdsShowing(owner.getUserId());
        collection.getHiddenInHouseholdIds().removeAll(offered);
        settings.hiddenInHouseholdIds().stream().filter(offered::contains)
                .forEach(collection.getHiddenInHouseholdIds()::add);
    }

    private Set<Long> readableOf(Collection<Long> recipeIds, CookpalUser reader) {
        return recipeIds.isEmpty() ? Set.of()
                : recipes.findIdsByOwnersAmong(cookbookAccess.visibleOwnerIds(reader), recipeIds);
    }

    private static <T> Set<T> without(Set<T> all, Predicate<T> excluded) {
        var kept = new HashSet<>(all);
        kept.removeIf(excluded);
        return kept;
    }
}
