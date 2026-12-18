package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The known names inside a name: a known word stays, an unknown one is replaced by the known words it starts and
 * ends with ("Rinderminutensteak" by "rinder" and "steak"). Works the same in every language.
 *
 * @param parts   the known names, in order
 * @param changed whether a word was replaced by the known names inside it, or dropped for having none
 */
public record InnerNames(List<String> parts, boolean changed) {

    public static InnerNames of(String name, Predicate<String> known) {
        var parts = new ArrayList<String>();
        var changed = false;
        for (var word : TextAnalysis.wordsAsWritten(name)) {
            if (known.test(word)) {
                parts.add(word);
            } else {
                parts.addAll(bestEdges(word, known));
                changed = true;
            }
        }
        return new InnerNames(List.copyOf(parts), changed);
    }

    public String name() {
        return String.join(" ", parts);
    }

    /** The known start and end that together cover the most letters; either may be missing. */
    private static List<String> bestEdges(String word, Predicate<String> known) {
        var starts = CompoundSplitter.knownEdges(word, known, true);
        var ends = CompoundSplitter.knownEdges(word, known, false);
        var options = new ArrayList<List<String>>();
        starts.forEach(start -> ends.stream()
                .filter(end -> start.length() + end.length() <= word.length())
                .forEach(end -> options.add(List.of(start, end))));
        // An end wins a tie; max keeps the first of equals.
        Stream.concat(ends.stream(), starts.stream()).forEach(edge -> options.add(List.of(edge)));
        return options.stream().max(Comparator.comparingInt(InnerNames::letters)).orElse(List.of());
    }

    private static int letters(List<String> edges) {
        return edges.stream().mapToInt(String::length).sum();
    }
}
