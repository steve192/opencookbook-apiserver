package com.sterul.opencookbookapiserver.services.shopping.sync;

import java.util.Objects;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.shopping.ItemSource;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;

/** Counts what people changed on items into the request's audit entry. */
@Component
class ShoppingAuditFacts {

    private final AuditContext audit;

    ShoppingAuditFacts(AuditContext audit) {
        this.audit = audit;
    }

    @EventListener
    void on(ShoppingItemChanged changed) {
        switch (changed.kind()) {
            case ADDED -> countAddition(changed);
            case BOUGHT -> audit.count(AuditDetail.ITEMS_BOUGHT);
            case RESTORED -> audit.count(AuditDetail.ITEMS_RESTORED);
            case REMOVED -> audit.count(AuditDetail.ITEMS_REMOVED);
            case RENAMED, SPEC_CHANGED, AISLE_CHANGED, PRIORITIZED, UNPRIORITIZED -> audit.count(AuditDetail.ITEMS_EDITED);
        }
    }

    /** One origin per item at most, so what no origin counts was typed. */
    private void countAddition(ShoppingItemChanged added) {
        audit.count(AuditDetail.ITEMS_ADDED);
        if (added.fromSuggestion()) {
            audit.count(AuditDetail.ITEMS_ADDED_FROM_SUGGESTION);
        } else if (added.sources().stream().map(ItemSource::getPlanDate).anyMatch(Objects::nonNull)) {
            audit.count(AuditDetail.ITEMS_ADDED_FOR_MEAL);
        } else if (!added.sources().isEmpty()) {
            audit.count(AuditDetail.ITEMS_ADDED_FOR_RECIPE);
        }
    }
}
