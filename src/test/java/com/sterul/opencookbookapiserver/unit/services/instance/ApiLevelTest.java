package com.sterul.opencookbookapiserver.unit.services.instance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.Period;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.web.accept.SemanticApiVersionParser;

import com.sterul.opencookbookapiserver.services.instance.ApiLevel;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel.Release;

/** The rules of docs/api-compatibility.md. */
class ApiLevelTest {

    /** Old apps are served while fewer newer levels exist than this... */
    private static final int KEPT_LEVELS = 5;
    /** ...or while the next level is younger than this, measured to the newest level. */
    private static final Period KEPT_FOR = Period.ofMonths(1);

    @Test
    void everyLevelConstantIsListedOnce() {
        var constants = Arrays.stream(ApiLevel.class.getFields())
                .filter(field -> Modifier.isStatic(field.getModifiers()) && field.getName().matches("L\\d+"))
                .map(ApiLevelTest::valueOf)
                .sorted()
                .toList();
        var listed = ApiLevel.SUPPORTED.stream().map(Release::level).sorted().toList();

        assertEquals(constants, listed);
    }

    @Test
    void levelsAscendByOneAndNeverGetOlder() {
        var levels = ApiLevel.SUPPORTED;
        for (var i = 1; i < levels.size(); i++) {
            assertEquals(levels.get(i - 1).number() + 1, levels.get(i).number(), "level after " + levels.get(i - 1));
            assertFalse(levels.get(i).added().isBefore(levels.get(i - 1).added()), levels.get(i) + " is older");
        }
    }

    @Test
    void noExpiredLevelIsStillServed() {
        assertEquals(List.of(), expired(ApiLevel.SUPPORTED),
                "Delete these levels and the branches the compiler then points to");
    }

    @Test
    void aLevelExpiresOnlyWithEnoughNewerLevelsThatAreOldEnough() {
        var start = LocalDate.of(2027, 1, 1);

        assertEquals(List.of(), expired(levels(start, Period.ofYears(1), 5)), "too few newer levels");
        assertEquals(List.of(), expired(levels(start, Period.ofDays(1), 6)), "the next level is too young");
        assertEquals(List.of("1"), expired(levels(start, Period.ofMonths(1), 6)));
        assertEquals(List.of("1", "2"), expired(levels(start, Period.ofMonths(1), 7)));
    }

    @Test
    void aBranchServesItsLevelAndOlderOnly() {
        var parser = new SemanticApiVersionParser();

        assertTrue(ApiLevel.atMost(parser.parseVersion("1"), "1"));
        assertTrue(ApiLevel.atMost(parser.parseVersion("1"), "2"));
        assertFalse(ApiLevel.atMost(parser.parseVersion("2"), "1"));
    }

    private static List<String> expired(List<Release> levels) {
        var newest = levels.getLast().added();
        return IntStream.range(0, levels.size() - 1)
                .filter(i -> levels.size() - 1 - i >= KEPT_LEVELS)
                .filter(i -> !levels.get(i + 1).added().plus(KEPT_FOR).isAfter(newest))
                .mapToObj(i -> levels.get(i).level())
                .toList();
    }

    private static List<Release> levels(LocalDate first, Period apart, int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new Release(String.valueOf(i + 1), first.plus(apart.multipliedBy(i))))
                .toList();
    }

    private static String valueOf(Field constant) {
        try {
            return (String) constant.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
