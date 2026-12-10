package com.sterul.opencookbookapiserver.services.shopping;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.shopping.ItemStatus;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingList;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingRegular;
import com.sterul.opencookbookapiserver.repositories.ShoppingItemRepository;
import com.sterul.opencookbookapiserver.repositories.ShoppingListRepository;
import com.sterul.opencookbookapiserver.repositories.ShoppingListRepository.ListFigures;
import com.sterul.opencookbookapiserver.repositories.ShoppingRegularRepository;
import com.sterul.opencookbookapiserver.repositories.ShoppingStapleRepository;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;
import com.sterul.opencookbookapiserver.services.insights.Recent;

/** How shopping lists are used, for administrators: state from the shopping tables, behavior from the audit log. */
@Service
public class ShoppingInsights {

    /** Every way items get onto, off or through a list. */
    public static final Set<AuditAction> ITEM_CHANGES = EnumSet.of(AuditAction.SHOPPING_OPS_APPLIED,
            AuditAction.SHOPPING_LINES_IMPORTED);
    private static final Set<AuditAction> BRING_EXPORTS = EnumSet.of(AuditAction.BRING_EXPORT_CREATED,
            AuditAction.BRING_LINES_EXPORT_CREATED);

    private final ShoppingListRepository lists;
    private final ShoppingItemRepository items;
    private final ShoppingRegularRepository regulars;
    private final ShoppingStapleRepository staples;
    private final AuditStatistics auditLog;
    private final Recent recent;

    public ShoppingInsights(ShoppingListRepository lists, ShoppingItemRepository items,
            ShoppingRegularRepository regulars, ShoppingStapleRepository staples, AuditStatistics auditLog,
            Recent recent) {
        this.lists = lists;
        this.items = items;
        this.regulars = regulars;
        this.staples = staples;
        this.auditLog = auditLog;
        this.recent = recent;
    }

    /** Items added recently, by where they came from; each item counts for one origin. */
    public record Additions(long typed, long fromSuggestion, long forMeal, long forRecipe) {
    }

    /** Suggestions of regular items put off or muted recently; those taken are additions from a suggestion. */
    public record Suggestions(long postponed, long muted) {
    }

    /**
     * Behavior is recent, state is now.
     *
     * @param medianSecondsListedToBought null when nothing was bought recently
     * @param householdListsInJointUse household lists more than one person changed recently
     */
    public record Overview(long lists, long householdLists, long peopleWithAList, long itemsOnLists,
            long regularsWithARhythm, long listsWithARhythm, long mutedRegulars, long staples,
            Long medianSecondsListedToBought, long listsChanged, long peopleChangingLists, Additions additions,
            long itemsBought, long itemsRemoved, long bringExports, long householdListsInJointUse,
            Suggestions suggestions) {
    }

    /** One list with what is on it now and how it was used recently. */
    public record ListUse(ShoppingList list, long itemsOnList, long boughtRecently, long regularItems,
            long peopleChanging) {
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        var median = items.findMedianSecondsListedToBought(recent.start());
        var householdLists = lists.findHouseholdListIds();
        return new Overview(
                lists.count(),
                householdLists.size(),
                lists.countPeopleWithAList(),
                items.countByStatusAndDeletedFalse(ItemStatus.ACTIVE),
                regulars.countByRhythmSecondsNotNull(),
                regulars.countListsWithARhythm(),
                regulars.countByMutedTrue(),
                staples.countByStapleTrue(),
                median == null ? null : Math.round(median),
                auditLog.targets(ITEM_CHANGES),
                auditLog.people(ITEM_CHANGES),
                additions(),
                auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_BOUGHT),
                auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_REMOVED),
                auditLog.succeeded(BRING_EXPORTS),
                inJointUse(householdLists),
                suggestions());
    }

    /** One snapshot for both queries: a list created in between has no figures. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<ListUse> lists() {
        var figures = lists.findFigures(recent.start()).stream()
                .collect(Collectors.toMap(ListFigures::getId, Function.identity()));
        var people = auditLog.peopleByTarget(ITEM_CHANGES);
        return lists.findAllWithScope().stream().map(list -> {
            var figure = figures.get(list.getId());
            return new ListUse(list, figure.getItemsOnList(), figure.getBoughtSince(), figure.getRegularItems(),
                    people.getOrDefault(String.valueOf(list.getId()), 0L));
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<ShoppingRegular> regulars() {
        return regulars.findAllWithList();
    }

    private Additions additions() {
        var added = auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_ADDED);
        var fromSuggestion = auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_ADDED_FROM_SUGGESTION);
        var forMeal = auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_ADDED_FOR_MEAL);
        var forRecipe = auditLog.sum(ITEM_CHANGES, AuditDetail.ITEMS_ADDED_FOR_RECIPE);
        return new Additions(added - fromSuggestion - forMeal - forRecipe, fromSuggestion, forMeal, forRecipe);
    }

    private long inJointUse(List<Long> listIds) {
        var people = auditLog.peopleByTarget(ITEM_CHANGES);
        return listIds.stream()
                .filter(id -> people.getOrDefault(String.valueOf(id), 0L) > 1)
                .count();
    }

    private Suggestions suggestions() {
        var muted = auditLog.succeededWith(EnumSet.of(AuditAction.SHOPPING_SUGGESTION_MUTE_SET), AuditDetail.MUTED,
                true);
        return new Suggestions(auditLog.succeeded(EnumSet.of(AuditAction.SHOPPING_SUGGESTION_POSTPONED)), muted);
    }
}
