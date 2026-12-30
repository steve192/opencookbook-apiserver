package com.sterul.opencookbookapiserver.controllers.diary.requests;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.controllers.diary.responses.UsualPortion;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.entities.diary.PortionSize;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

/**
 * @param packageSize in the unit of the product; left out where nobody knows
 * @param portion     left out where nobody said
 */
public record ProductSizesRequest(@Positive @Max(100_000) Float packageSize, @Valid UsualPortion portion) {

    @AssertTrue
    @JsonIgnore
    public boolean isPackageKnownWhereItCounts() {
        return packageSize != null || portion == null || portion.kind() != PortionKind.PACKAGE;
    }

    public PortionSize portionSize() {
        return portion == null ? null : portion.toPortionSize();
    }
}
