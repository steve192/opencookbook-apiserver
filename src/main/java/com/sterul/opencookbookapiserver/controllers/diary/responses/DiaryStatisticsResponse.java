package com.sterul.opencookbookapiserver.controllers.diary.responses;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.services.diary.DiaryStatisticsService;

/** @param days those with entries, in order */
public record DiaryStatisticsResponse(List<Day> days, List<Source> sources) {

    /**
     * @param nutrients    summed over the entries that know them; null where none does
     * @param knownForKcal per nutrient the energy of the entries that know it
     */
    public record Day(LocalDate day, Nutrients nutrients, Nutrients knownForKcal) {
    }

    /** One thing and all you had of it, by its latest entry. */
    public record Source(DiaryEntryResponse last, int times, Nutrients nutrients) {
    }

    public static DiaryStatisticsResponse of(DiaryStatisticsService.Statistics statistics,
            Function<DiaryEntry, DiaryEntryResponse> response) {
        return new DiaryStatisticsResponse(
                statistics.days().stream().map(day -> new Day(day.day(), Nutrients.of(day.totals().sums()),
                        Nutrients.of(day.totals().knownForKcal()))).toList(),
                statistics.sources().stream().map(source -> new Source(response.apply(source.last()),
                        source.times(), Nutrients.of(source.totals().sums()))).toList());
    }
}
