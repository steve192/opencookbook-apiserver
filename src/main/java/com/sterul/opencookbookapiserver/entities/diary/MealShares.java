package com.sterul.opencookbookapiserver.entities.diary;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** How much of a day's target each meal gets, in percent; together the whole day. */
@Embeddable
public record MealShares(
        @Column(name = "breakfast_percent") Integer breakfast,
        @Column(name = "lunch_percent") Integer lunch,
        @Column(name = "dinner_percent") Integer dinner,
        @Column(name = "snack_percent") Integer snack) {
}
