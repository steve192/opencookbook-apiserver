package com.sterul.opencookbookapiserver.entities.shopping;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A meal an item was imported for. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ItemSource {

    @Column(nullable = false)
    private String title;

    /** Null for a recipe imported from the recipe screen. */
    private LocalDate planDate;

    /** The weekplan meal; null for a recipe imported from the recipe screen. */
    @Column(length = 36)
    private String mealId;

    /** This meal's part of the item's spec; null when it asked for no amount. */
    private String spec;
}
