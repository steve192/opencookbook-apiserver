package com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.sterul.opencookbookapiserver.services.nutrition.calculation.LineStatus;
import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;
import com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation.EvaluationKitchen.CookedLine;
import com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation.EvaluationKitchen.CookedLine.Outcome;
import com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation.EvaluationKitchen.CookedRecipe;

/**
 * The published recipes (catalogue-data/gold/recipes-published.tsv): ingredient lines of recipe sites in every
 * catalogue language, each labelled with the foods it may mean. Every language has to find and weigh its foods equally
 * well, and a user cooking from every language gets what single-language users get. The ceilings are shares of a
 * language's lines, the same for every language, set to the measured values; they only go down. The report, with the
 * energy the sites state, goes to catalogue-data/local/ where that folder exists.
 */
class PublishedRecipesTest {

    private static final List<String> LANGUAGES = ShippedCatalogueDataset.READER.manifest().languages();
    private static final Path REPORT = Path.of("catalogue-data", "local", "published-recipes-report.txt");

    /** Ceilings at what the worst language reaches, so that no language may get worse. */
    private static final double SILENTLY_WRONG_CEILING = 0.046;
    private static final double MISSED_CEILING = 0.044;
    /** Of the lines linked to a food and stating an amount, those the calculator cannot weigh. */
    private static final double UNWEIGHED_CEILING = 0.095;
    private static final int ORDERS = 3;
    private static final int MIXED_DIFFERENCES_CEILING = 2;

    private static List<GoldRecipe> recipes;
    /** Each recipe cooked by a user whose account is in its language, by id. */
    private static final Map<String, CookedRecipe> alone = new LinkedHashMap<>();
    private static final StringBuilder report = new StringBuilder();

    @BeforeAll
    static void cookEveryRecipeAlone() throws IOException {
        recipes = GoldRecipe.published();
        for (var language : LANGUAGES) {
            var kitchen = new EvaluationKitchen(language);
            recipes.stream().filter(recipe -> recipe.language().equals(language))
                    .forEach(recipe -> alone.put(recipe.id(), kitchen.cook(recipe)));
        }
    }

    @AfterAll
    static void writeReport() throws IOException {
        report.append("\nkcal per serving, calculated / stated by the site\n");
        alone.values().forEach(cooked -> report.append("%s: %.0f / %s%n".formatted(cooked.recipe().id(), cooked.kcalPerServing(),
                cooked.recipe().statedKcalPerServing() == null ? "-" : "%.0f".formatted(cooked.recipe().statedKcalPerServing()))));
        System.out.println(report);
        if (Files.isDirectory(REPORT.getParent())) {
            Files.writeString(REPORT, report);
        }
    }

    @Test
    void everyLanguageFindsTheFoodsEquallyWell() {
        report.append("Foods per language, each recipe cooked by a user of its language\n");
        assertAll(LANGUAGES.stream().map(language -> (Executable) () -> {
            var lines = linesIn(language);
            assertFalse(lines.isEmpty(), language + ": no recipes");
            var outcomes = lines.stream().collect(Collectors.groupingBy(CookedLine::outcome, Collectors.counting()));
            report.append("%s: %d lines, %s%n".formatted(language, lines.size(), outcomes));
            lines.stream().filter(line -> line.outcome() != Outcome.RIGHT).forEach(line -> report.append("    %s %s: %s as %s, expected %s%n"
                    .formatted(line.outcome(), line.gold().text(), line.name(), line.foodKey(), line.gold().expected())));
            var wrong = share(lines, line -> line.outcome() == Outcome.SILENTLY_WRONG);
            var missed = share(lines, line -> line.outcome() == Outcome.MISSED);
            assertTrue(wrong <= SILENTLY_WRONG_CEILING, language + ": " + percent(wrong) + " of lines silently wrong");
            assertTrue(missed <= MISSED_CEILING, language + ": " + percent(missed) + " of lines missed");
        }));
    }

    @Test
    void everyLanguageWeighsItsFoodsEquallyWell() {
        report.append("\nLinked lines with an amount the calculator cannot weigh\n");
        assertAll(LANGUAGES.stream().map(language -> (Executable) () -> {
            var weighable = linesIn(language).stream()
                    .filter(line -> line.foodKey() != null && line.status() != LineStatus.NO_AMOUNT)
                    .toList();
            assertFalse(weighable.isEmpty(), language + ": no linked line with an amount");
            var unweighed = weighable.stream().filter(line -> line.status() != LineStatus.RESOLVED).toList();
            report.append("%s: %d of %d%n".formatted(language, unweighed.size(), weighable.size()));
            unweighed.forEach(line -> report.append("    %s %s: %s%n".formatted(line.status(), line.gold().text(), line.foodKey())));
            var share = (double) unweighed.size() / weighable.size();
            assertTrue(share <= UNWEIGHED_CEILING, language + ": " + percent(share) + " of linked lines not weighed");
        }));
    }

    @Test
    void aUserCookingFromEveryLanguageGetsWhatSingleLanguageUsersGet() {
        report.append("\nEvery recipe in one cookbook, against each recipe alone\n");
        var users = new ArrayList<Executable>();
        var accounts = new ArrayList<String>(LANGUAGES);
        // An account whose language is not known yet
        accounts.add(null);
        for (var account : accounts) {
            for (var order = 0; order < ORDERS; order++) {
                users.add(compared(account + ", order " + order, mixed(account, order, null)));
            }
        }
        var first = LANGUAGES.getFirst();
        var last = LANGUAGES.getLast();
        users.add(compared(first + " switching to " + last + " halfway", mixed(first, 0, last)));
        assertAll(users);
    }

    private static List<CookedLine> linesIn(String language) {
        return alone.values().stream().filter(cooked -> cooked.recipe().language().equals(language))
                .flatMap(cooked -> cooked.lines().stream()).toList();
    }

    private static Executable compared(String user, Map<String, CookedRecipe> cooked) {
        var differing = new ArrayList<String>();
        cooked.forEach((id, recipe) -> {
            var single = alone.get(id);
            for (var index = 0; index < recipe.lines().size(); index++) {
                var mine = recipe.lines().get(index);
                var theirs = single.lines().get(index);
                if (!Objects.equals(mine.foodKey(), theirs.foodKey())) {
                    differing.add("%s: %s as %s, alone %s".formatted(id, mine.gold().text(), mine.foodKey(), theirs.foodKey()));
                }
            }
        });
        report.append("%s: %d lines differ%n".formatted(user, differing.size()));
        differing.forEach(line -> report.append("    " + line + "\n"));
        return () -> assertTrue(differing.size() <= MIXED_DIFFERENCES_CEILING, user + ": " + differing);
    }

    /** Every recipe in one cookbook, in a shuffled order, the account switching language halfway if asked. */
    private static Map<String, CookedRecipe> mixed(String account, int order, String switchTo) {
        var shuffled = new ArrayList<>(recipes);
        Collections.shuffle(shuffled, new Random(order));
        var kitchen = new EvaluationKitchen(account);
        var cooked = new HashMap<String, CookedRecipe>();
        for (var index = 0; index < shuffled.size(); index++) {
            if (switchTo != null && index == shuffled.size() / 2) {
                kitchen.switchLanguage(switchTo);
            }
            cooked.put(shuffled.get(index).id(), kitchen.cook(shuffled.get(index)));
        }
        return cooked;
    }

    private static double share(List<CookedLine> lines, Predicate<CookedLine> counted) {
        return (double) lines.stream().filter(counted).count() / lines.size();
    }

    private static String percent(double share) {
        return "%.1f %%".formatted(share * 100);
    }
}
