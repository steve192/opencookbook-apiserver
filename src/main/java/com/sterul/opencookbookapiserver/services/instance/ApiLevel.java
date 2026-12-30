package com.sterul.opencookbookapiserver.services.instance;

import java.time.LocalDate;
import java.util.List;

import org.springframework.web.accept.SemanticApiVersionParser.Version;

/**
 * The API levels this server serves. Raised by hand, see docs/api-compatibility.md. Strings, so a
 * mapping can name one in its {@code version}.
 */
public final class ApiLevel {

    /** Carries the app's level; without it a request gets the newest. */
    public static final String HEADER = "CookPal-Api-Level";

    public static final String L1 = "1";
    /** Ingredient scans. */
    public static final String L2 = "2";
    /** Unit words for the recipe editor; the account's language is set in the app, not by signing in. */
    public static final String L3 = "3";

    /** Reporting which recipe a scan became; keeping donated scans when deleting an account; handwriting in scans. */
    public static final String L4 = "4";
    /** Notes on recipes. */
    public static final String L5 = "5";

    /** Collections in place of groups; favourites, cooked days and other names of ingredients. */
    public static final String L6 = "6";

    /** Voice models from the server. */
    public static final String L7 = "7";

    /** The food diary, and features only some people have. */
    public static final String L8 = "8";

    /** Tracking what goes into a dish while cooking it, with or without a recipe. */
    public static final String L9 = "9";

    /** Reading the nutrition table, brand and name on a package. */
    public static final String L10 = "10";

    /** Products of Open Food Facts beside our own; portion sizes of products, and counting pieces of them; which units depend on the food. */
    public static final String L11 = "11";

    /** Oldest first: the first is the oldest app level served, the last is this server's own. */
    public static final List<Release> SUPPORTED = List.of(
            new Release(L1, LocalDate.of(2026, 12, 14)),
            new Release(L2, LocalDate.of(2026, 12, 14)),
            new Release(L3, LocalDate.of(2026, 12, 19)),
            new Release(L4, LocalDate.of(2026, 12, 26)),
            new Release(L5, LocalDate.of(2026, 12, 27)),
            new Release(L6, LocalDate.of(2026, 12, 27)),
            new Release(L7, LocalDate.of(2026, 12, 27)),
            new Release(L8, LocalDate.of(2026, 12, 28)),
            new Release(L9, LocalDate.of(2026, 12, 28)),
            new Release(L10, LocalDate.of(2026, 12, 29)),
            new Release(L11, LocalDate.of(2026, 12, 29)));

    private ApiLevel() {
    }

    public static Release newest() {
        return SUPPORTED.getLast();
    }

    public static Release oldest() {
        return SUPPORTED.getFirst();
    }

    /**
     * For a branch serving old apps: name the newest level it serves, so deleting that level breaks the build there.
     *
     * @param client the requesting app's level, as Spring passes it to a controller
     */
    public static boolean atMost(Version client, String level) {
        return client.getMajor() <= Integer.parseInt(level);
    }

    public record Release(String level, LocalDate added) {

        public int number() {
            return Integer.parseInt(level);
        }
    }
}
