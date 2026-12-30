package com.sterul.opencookbookapiserver.entities.diary;

import java.util.Arrays;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DiaryUnit {
    SERVING(null), GRAM("g"), MILLILITRE("ml");

    private final String symbol;

    /** @return null for null and for what is none of them */
    public static DiaryUnit ofSymbol(String symbol) {
        return Arrays.stream(values()).filter(unit -> unit.symbol != null && unit.symbol.equals(symbol)).findFirst().orElse(null);
    }
}
