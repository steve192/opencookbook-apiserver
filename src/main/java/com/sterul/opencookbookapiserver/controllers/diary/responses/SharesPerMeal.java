package com.sterul.opencookbookapiserver.controllers.diary.responses;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.entities.diary.MealShares;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** What each meal gets of a day's target, in percent. */
public record SharesPerMeal(@NotNull @Min(0) Integer breakfast, @NotNull @Min(0) Integer lunch,
        @NotNull @Min(0) Integer dinner, @NotNull @Min(0) Integer snack) {

    private static final long WHOLE_DAY = 100;

    /** Null where the day isn't divided. */
    public static SharesPerMeal of(MealShares shares) {
        return shares == null ? null : new SharesPerMeal(shares.breakfast(), shares.lunch(), shares.dinner(), shares.snack());
    }

    @AssertTrue
    @JsonIgnore
    public boolean isWholeDay() {
        return breakfast == null || lunch == null || dinner == null || snack == null
                || (long) breakfast + lunch + dinner + snack == WHOLE_DAY;
    }

    public MealShares toShares() {
        return new MealShares(breakfast, lunch, dinner, snack);
    }
}
