package com.sterul.opencookbookapiserver.entities.diary;

import java.util.Arrays;
import java.util.Optional;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** How people have a product: counted in something that has a size, by the package, or weighed every time. */
@Getter
@RequiredArgsConstructor
public enum PortionKind {
    PIECE("piece"), SLICE("slice"), BAR("bar"), PORTION("portion"), PACKAGE(null), WEIGHED(null);

    /** Of the unit in recipes; null for what has no size of its own. */
    private final String unitKey;

    public boolean hasSize() {
        return unitKey != null;
    }

    public static Optional<PortionKind> ofUnitKey(String key) {
        return Arrays.stream(values()).filter(kind -> key.equals(kind.unitKey)).findFirst();
    }
}
