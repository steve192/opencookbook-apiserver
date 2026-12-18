package com.sterul.opencookbookapiserver.unit.services.shopping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.shopping.placement.InnerNames;

class InnerNamesTest {

    private static final Predicate<String> KNOWN = Set.of("rinder", "steak", "shampoo", "kartoffel", "schokolade", "hase",
            "erdbeer")::contains;

    @Test
    void anUnknownWordKeepsTheKnownWordItEndsWith() {
        var inner = InnerNames.of("Minutensteak", KNOWN);

        assertEquals(List.of("steak"), inner.parts());
        assertTrue(inner.changed());
    }

    @Test
    void anUnknownWordKeepsTheKnownWordItStartsWith() {
        var inner = InnerNames.of("Kartoffelbrei", KNOWN);

        assertEquals(List.of("kartoffel"), inner.parts());
        assertTrue(inner.changed());
    }

    @Test
    void bothKnownEdgesStayAndTheUnknownMiddleGoes() {
        var inner = InnerNames.of("Rinderminutensteak", KNOWN);

        assertEquals("rinder steak", inner.name());
        assertTrue(inner.changed());
    }

    @Test
    void unknownWordsOfSeveralAreDropped() {
        var inner = InnerNames.of("dry shampoo", KNOWN);

        assertEquals(List.of("shampoo"), inner.parts());
        assertTrue(inner.changed());
    }

    @Test
    void aCompoundOfKnownWordsIsSplitIntoThem() {
        var inner = InnerNames.of("Schokoladenhase", KNOWN);

        assertEquals(List.of("schokolade", "hase"), inner.parts());
        assertTrue(inner.changed());
    }

    @Test
    void knownWordsStayWhole() {
        var inner = InnerNames.of("Erdbeer-Shampoo", KNOWN);

        assertEquals(List.of("erdbeer", "shampoo"), inner.parts());
        assertFalse(inner.changed());
    }

    @Test
    void anEdgeNeedsFourLettersAndLeavesThree() {
        Predicate<String> known = Set.of("ei", "eier", "teak")::contains;

        assertEquals(List.of(), InnerNames.of("Eimer", known).parts());
        assertEquals(List.of(), InnerNames.of("Steak", known).parts());
        assertEquals(List.of("eier"), InnerNames.of("Eierbox", known).parts());
    }

    @Test
    void aNameWithNothingKnownKeepsNothing() {
        var inner = InnerNames.of("Zauberpulver", KNOWN);

        assertEquals(List.of(), inner.parts());
        assertTrue(inner.changed());
    }
}
