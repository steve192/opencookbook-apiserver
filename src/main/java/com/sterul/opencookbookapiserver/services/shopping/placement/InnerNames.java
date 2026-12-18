package com.sterul.opencookbookapiserver.services.shopping.placement;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.sterul.opencookbookapiserver.services.catalogue.IngredientNames;

/**
 * The known names inside a name: a known word stays, an unknown one keeps the known words it starts and ends
 * with ("rinder-minuten-steak" keeps "rinder" and "steak"). Works the same in every language.
 *
 * @param parts   the known names, in order
 * @param changed whether a word was replaced by the known names inside it, or dropped for having none
 */
public record InnerNames(List<String> parts, boolean changed) {

    /** Shorter edges are too often chance letters. */
    static final int SHORTEST_EDGE = 4;
    /** An edge leaves at least this many letters; fewer are an ending or a joining letter ("kartoffel-n"). */
    static final int SHORTEST_REST = 3;
    private static final Pattern NOT_LETTERS = Pattern.compile("[^\\p{L}]+");

    public static InnerNames of(String name, Predicate<String> known) {
        var parts = new ArrayList<String>();
        var changed = false;
        for (var word : words(name)) {
            if (known.test(word)) {
                parts.add(word);
                continue;
            }
            var edges = knownEdges(word, known);
            parts.addAll(edges);
            changed = true;
        }
        return new InnerNames(List.copyOf(parts), changed);
    }

    public String name() {
        return String.join(" ", parts);
    }

    private static List<String> words(String name) {
        return Arrays.stream(NOT_LETTERS.split(IngredientNames.normalise(name))).filter(word -> !word.isEmpty()).toList();
    }

    /** The known start and end that together cover the most letters; either may be missing. */
    private static List<String> knownEdges(String word, Predicate<String> known) {
        var starts = knownEdges(word, known, true);
        var ends = knownEdges(word, known, false);
        var options = new ArrayList<List<String>>();
        starts.forEach(start -> ends.stream()
                .filter(end -> start.length() + end.length() <= word.length())
                .forEach(end -> options.add(List.of(start, end))));
        Stream.concat(starts.stream(), ends.stream()).forEach(edge -> options.add(List.of(edge)));
        return options.stream().max(Comparator.comparingInt(InnerNames::covered)).orElse(List.of());
    }

    private static List<String> knownEdges(String word, Predicate<String> known, boolean atStart) {
        var edges = new ArrayList<String>();
        for (var length = SHORTEST_EDGE; length <= word.length() - SHORTEST_REST; length++) {
            var edge = atStart ? word.substring(0, length) : word.substring(word.length() - length);
            if (known.test(edge)) {
                edges.add(edge);
            }
        }
        return edges;
    }

    private static int covered(List<String> edges) {
        return edges.stream().mapToInt(String::length).sum();
    }
}
