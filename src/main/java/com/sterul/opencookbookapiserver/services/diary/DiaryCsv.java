package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;

/** Somebody's whole diary as a spreadsheet file (RFC 4180). */
public final class DiaryCsv {

    private static final String LINE_END = "\r\n";
    private static final String HEADER = String.join(",", "day", "meal", "name", "amount", "unit", "energy_kcal", "fat_g",
            "saturated_fat_g", "carbohydrates_g", "sugar_g", "fibre_g", "protein_g", "salt_g");
    /** A spreadsheet runs a cell starting with one of these as a formula. */
    private static final String FORMULA_STARTS = "=+-@\t\r";

    private DiaryCsv() {
    }

    public static String of(List<DiaryEntry> entries) {
        return entries.stream().map(DiaryCsv::line).collect(Collectors.joining("", HEADER + LINE_END, ""));
    }

    private static String line(DiaryEntry entry) {
        var nutrients = entry.getNutrients();
        return Stream.of(entry.getEatenOn(), entry.getMeal(), text(entry.getName()), entry.getAmount(), entry.getUnit(),
                        nutrients.getEnergyKcal(), nutrients.getFat(), nutrients.getSaturatedFat(),
                        nutrients.getCarbohydrates(), nutrients.getSugar(), nutrients.getFibre(), nutrients.getProtein(),
                        nutrients.getSalt())
                .map(value -> Objects.toString(value, ""))
                .collect(Collectors.joining(",", "", LINE_END));
    }

    private static String text(String name) {
        var harmless = FORMULA_STARTS.chars().anyMatch(start -> name.indexOf(start) == 0) ? "'" + name : name;
        return '"' + harmless.replace("\"", "\"\"") + '"';
    }
}
