package com.sterul.opencookbookapiserver.unit.services.nutrition.evaluation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * A recipe and what is known about it: the energy its source states, the food each line means, or both.
 *
 * @param statedKcalPerServing null where the source states none
 */
public record GoldRecipe(String id, String language, int servings, Double statedKcalPerServing, List<Line> lines) {

    /**
     * Written as one line, or as amount, unit and name where the source gives them apart.
     *
     * @param expected the foods the line may mean, empty for "no food"; null where nobody labelled it
     */
    public record Line(String written, Float amount, String unit, String name, Set<String> expected) {

        public static Line written(String written, Set<String> expected) {
            return new Line(written, null, null, null, expected);
        }

        public static Line apart(Float amount, String unit, String name) {
            return new Line(null, amount, unit, name, null);
        }

        /** As it reads in a report. */
        public String text() {
            return written != null ? written : (amount == null ? "" : amount + " ") + unit + " " + name;
        }
    }

    public static final Path PUBLISHED = Path.of("catalogue-data", "gold", "recipes-published.tsv");
    /** Chefkoch recipes with their stated energy, never committed; written by fetch_gold_recipes.py. */
    public static final Path CHEFKOCH = Path.of("catalogue-data", "local", "gold-recipes.tsv");

    /**
     * recipe rows: recipe, id, language, servings, stated kcal per serving ("-" for none), source; line rows: line, recipe
     * id, line, expected keys ("|" between them, "-" for no food).
     */
    public static List<GoldRecipe> published() throws IOException {
        var recipes = new LinkedHashMap<String, GoldRecipe>();
        for (var columns : rows(PUBLISHED)) {
            if (columns[0].equals("recipe")) {
                recipes.put(columns[1], new GoldRecipe(columns[1], columns[2], Integer.parseInt(columns[3]),
                        columns[4].equals("-") ? null : Double.valueOf(columns[4]), new ArrayList<>()));
            } else {
                recipes.get(columns[1]).lines().add(Line.written(columns[2], expected(columns[3])));
            }
        }
        return List.copyOf(recipes.values());
    }

    /** recipe rows: recipe, id, servings, stated kcal per serving; line rows: line, recipe id, amount, unit, name. */
    public static List<GoldRecipe> chefkoch() throws IOException {
        var recipes = new LinkedHashMap<String, GoldRecipe>();
        for (var columns : rows(CHEFKOCH)) {
            if (columns[0].equals("recipe")) {
                recipes.put(columns[1], new GoldRecipe(columns[1], "de", Integer.parseInt(columns[2]), Double.parseDouble(columns[3]),
                        new ArrayList<>()));
            } else {
                recipes.get(columns[1]).lines().add(Line.apart(columns[2].isEmpty() ? null : Float.parseFloat(columns[2]), columns[3],
                        columns[4]));
            }
        }
        return List.copyOf(recipes.values());
    }

    private static Set<String> expected(String keys) {
        return keys.equals("-") ? Set.of() : Set.of(keys.split("\\|"));
    }

    private static List<String[]> rows(Path file) throws IOException {
        return Files.readAllLines(file).stream()
                .filter(row -> !row.isBlank() && !row.startsWith("#"))
                .map(row -> row.split("\t", -1))
                .toList();
    }
}
