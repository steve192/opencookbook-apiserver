package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * How people usually have a product.
 *
 * @param amount of one, in the unit of the product; null for PACKAGE and WEIGHED
 */
public record UsualPortion(@NotNull PortionKind kind, @Positive @Max(100_000) Float amount) {

    @AssertTrue
    @JsonIgnore
    public boolean isSizedByKind() {
        return kind == null || kind.hasSize() == (amount != null);
    }

    public static UsualPortion of(PortionSize portion) {
        return portion == null ? null : new UsualPortion(portion.getKind(), portion.getAmount());
    }

    public PortionSize toPortionSize() {
        return new PortionSize(kind, amount);
    }
}
