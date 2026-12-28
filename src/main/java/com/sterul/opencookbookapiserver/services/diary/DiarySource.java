package com.sterul.opencookbookapiserver.services.diary;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;

/** What entries have in common that are about the same thing; the name only counts where nothing else says it. */
record DiarySource(Long recipeId, Long catalogueFoodId, Long diaryFoodId, String name) {

    /** @return the entries about each thing, in their order */
    static Collection<List<DiaryEntry>> group(List<DiaryEntry> entries) {
        return entries.stream()
                .collect(Collectors.groupingBy(DiarySource::of, LinkedHashMap::new, Collectors.toList())).values();
    }

    private static DiarySource of(DiaryEntry entry) {
        var recipeId = entry.getRecipe() == null ? null : entry.getRecipe().getId();
        var catalogueFoodId = entry.getCatalogueFood() == null ? null : entry.getCatalogueFood().getId();
        var diaryFoodId = entry.getDiaryFood() == null ? null : entry.getDiaryFood().getId();
        var known = recipeId != null || catalogueFoodId != null || diaryFoodId != null;
        return new DiarySource(recipeId, catalogueFoodId, diaryFoodId, known ? null : entry.getName().toLowerCase(Locale.ROOT));
    }
}
