package com.sterul.opencookbookapiserver.controllers.shopping.requests;

import java.time.LocalDate;
import java.util.List;

import com.sterul.opencookbookapiserver.entities.shopping.ItemSource;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param planDate null for a recipe imported from the recipe screen
 * @param mealId   the weekplan meal; null for a recipe imported from the recipe screen
 * @param spec     this meal's part of the spec
 */
public record ItemSourceRequest(@NotBlank @Size(max = 255) String title, LocalDate planDate,
        @Pattern(regexp = ShoppingOpRequest.UUID_PATTERN) String mealId, @Size(max = 200) String spec) {

    public ItemSource toSource() {
        return new ItemSource(title.strip(), planDate, mealId, spec == null || spec.isBlank() ? null : spec.strip());
    }

    static List<ItemSource> toSources(List<ItemSourceRequest> requests) {
        return requests == null ? List.of() : requests.stream().map(ItemSourceRequest::toSource).toList();
    }
}
