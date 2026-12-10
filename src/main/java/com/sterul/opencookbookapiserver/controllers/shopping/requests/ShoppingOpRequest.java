package com.sterul.opencookbookapiserver.controllers.shopping.requests;

import java.time.Instant;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.catalogue.Aisle;
import com.sterul.opencookbookapiserver.services.shopping.sync.ShoppingOp;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * One op as a device sends it; which fields count depends on the type.
 *
 * @param at when it was made, by the device's clock; a client that is always online may leave it to the server's
 */
public record ShoppingOpRequest(
        @NotNull @Pattern(regexp = UUID_PATTERN) String opId,
        @NotNull Type type,
        @NotNull @Pattern(regexp = UUID_PATTERN) String itemId,
        Instant at,
        @Size(max = 120) String name,
        @Size(max = 200) String spec,
        Aisle aisle,
        @Pattern(regexp = ICON_PATTERN) String icon,
        @Size(max = 20) List<@Valid ItemSourceRequest> sources,
        Boolean prioritized,
        Boolean fromSuggestion,
        @Pattern(regexp = UUID_PATTERN) String mealId) {

    static final String UUID_PATTERN = "[0-9a-fA-F-]{36}";
    static final String ICON_PATTERN = "[a-z0-9_-]{1,64}";

    public enum Type {
        ADD, UPDATE, BUY, RESTORE, DELETE, REMOVE_MEAL
    }

    @AssertTrue(message = "a meal removal names its meal")
    @Schema(hidden = true)
    public boolean isMealNamed() {
        return type != Type.REMOVE_MEAL || mealId != null;
    }

    public ShoppingOp toOp() {
        return switch (type) {
            case ADD -> new ShoppingOp.Add(opId, itemId, at, name == null ? "" : name, spec, aisle, icon,
                    ItemSourceRequest.toSources(sources), Boolean.TRUE.equals(prioritized),
                    Boolean.TRUE.equals(fromSuggestion));
            case UPDATE -> new ShoppingOp.Update(opId, itemId, at, name, spec, aisle, prioritized);
            case BUY -> new ShoppingOp.Buy(opId, itemId, at);
            case RESTORE -> new ShoppingOp.Restore(opId, itemId, at, spec);
            case DELETE -> new ShoppingOp.Delete(opId, itemId, at);
            case REMOVE_MEAL -> new ShoppingOp.RemoveMeal(opId, itemId, at, mealId);
        };
    }
}
