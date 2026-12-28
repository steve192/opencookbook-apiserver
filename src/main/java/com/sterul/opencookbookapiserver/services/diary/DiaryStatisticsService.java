package com.sterul.opencookbookapiserver.services.diary;

import java.time.LocalDate;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;

/** Adds up a period of somebody's diary, so the app needn't load a year of entries. */
@Service
@Transactional(readOnly = true)
public class DiaryStatisticsService {

    private final DiaryEntryRepository entries;

    public DiaryStatisticsService(DiaryEntryRepository entries) {
        this.entries = entries;
    }

    /** @param days days with entries only, in order */
    public record Statistics(List<Day> days, List<Source> sources) {
    }

    public record Day(LocalDate day, NutrientTotals totals) {
    }

    /**
     * One thing and all somebody had of it.
     *
     * @param last the latest entry of it, for its name and picture
     */
    public record Source(DiaryEntry last, int times, NutrientTotals totals) {
    }

    public Statistics between(LocalDate from, LocalDate to, CookpalUser user) {
        var eatenThen = entries.findBetween(user.getUserId(), from, to);
        var days = eatenThen.stream().collect(Collectors.groupingBy(DiaryEntry::getEatenOn, TreeMap::new, Collectors.toList()));
        return new Statistics(
                days.entrySet().stream().map(day -> new Day(day.getKey(), NutrientTotals.of(day.getValue()))).toList(),
                DiarySource.group(eatenThen).stream()
                        .map(eaten -> new Source(eaten.getLast(), eaten.size(), NutrientTotals.of(eaten)))
                        .toList());
    }
}
