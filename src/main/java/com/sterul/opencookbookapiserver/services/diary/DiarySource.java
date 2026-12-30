package com.sterul.opencookbookapiserver.services.diary;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;

/** What entries have in common that are about the same thing; the name only counts where nothing else says it. */
record DiarySource(Long recipeId, Long catalogueFoodId, Long productId, String openFoodFactsBarcode, Long dishId, String name) {

    /** @return the entries about each thing, in their order */
    static Collection<List<DiaryEntry>> group(List<DiaryEntry> entries) {
        return entries.stream()
                .collect(Collectors.groupingBy(DiarySource::of, LinkedHashMap::new, Collectors.toList())).values();
    }

    private static DiarySource of(DiaryEntry entry) {
        var recipeId = entry.getRecipe() == null ? null : entry.getRecipe().getId();
        var catalogueFoodId = entry.getCatalogueFood() == null ? null : entry.getCatalogueFood().getId();
        var productId = entry.getProduct() == null ? null : entry.getProduct().getId();
        // A recipe is the same however it was cooked.
        var dishId = entry.getDish() == null || recipeId != null ? null : entry.getDish().getId();
        var known = recipeId != null || catalogueFoodId != null || productId != null
                || entry.getOpenFoodFactsBarcode() != null || dishId != null;
        return new DiarySource(recipeId, catalogueFoodId, productId, entry.getOpenFoodFactsBarcode(), dishId,
                known ? null : entry.getName().toLowerCase(Locale.ROOT));
    }
}
