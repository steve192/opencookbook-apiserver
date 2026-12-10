package com.sterul.opencookbookapiserver.services.shopping.sync;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;
import com.sterul.opencookbookapiserver.entities.shopping.ItemSource;

/**
 * One change a device made to a list, possibly while offline. Applied in the order the device made
 * them; an op whose id was applied before is skipped, so a retried batch does no harm.
 */
public sealed interface ShoppingOp {

    /** Null for ops the server makes itself, which are never retried. */
    String opId();

    /** Chosen by the device, so it can refer to an item it added offline. */
    String itemId();

    /** When the change was made, by the device's clock; dates the list's history, not the order. Null for now. */
    Instant at();

    /**
     * Adding a name already on the list asks for more of it.
     *
     * @param aisle null or {@code OTHER} to have the server place it
     * @param prioritized also prioritizes a name already on the list, never clears it
     * @param fromSuggestion a person took it from the list's suggestions of what it buys regularly
     */
    record Add(String opId, String itemId, Instant at, String name, String spec, Aisle aisle, String icon,
            List<ItemSource> sources, boolean prioritized, boolean fromSuggestion) implements ShoppingOp {
    }

    /** Null leaves a field as it is; a blank spec clears it; an aisle is a person's choice. */
    record Update(String opId, String itemId, Instant at, String name, String spec, Aisle aisle, Boolean prioritized)
            implements ShoppingOp {
    }

    record Buy(String opId, String itemId, Instant at) implements ShoppingOp {
    }

    record Restore(String opId, String itemId, Instant at, String spec) implements ShoppingOp {
    }

    record Delete(String opId, String itemId, Instant at) implements ShoppingOp {
    }

    /** The meal is off the plan: what it asked for goes, what else the item is for stays. */
    record RemoveMeal(String opId, String itemId, Instant at, String mealId) implements ShoppingOp {
    }
}
