package com.sterul.opencookbookapiserver.math;

import java.util.Collection;
import java.util.Optional;

public final class Medians {

    private Medians() {
    }

    /** The middle value, or halfway between the two in the middle; empty for none. */
    public static Optional<Double> of(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return Optional.empty();
        }
        var sorted = values.stream().map(Number::doubleValue).sorted().toList();
        var middle = sorted.size() / 2;
        return Optional.of(sorted.size() % 2 == 1
                ? sorted.get(middle)
                : (sorted.get(middle - 1) + sorted.get(middle)) / 2);
    }
}
