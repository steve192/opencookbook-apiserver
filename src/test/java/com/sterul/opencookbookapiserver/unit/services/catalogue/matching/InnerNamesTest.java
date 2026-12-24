package com.sterul.opencookbookapiserver.unit.services.catalogue.matching;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.catalogue.matching.InnerNames;

class InnerNamesTest {

    @Test
    void anEndlessWordIsNoFailure() {
        var word = "l'".repeat(20_000) + "eau";

        assertEquals(List.of(word), InnerNames.of(word, known -> true).parts());
    }

    private static final Predicate<String> KNOWN = Set.of("rinder", "steak", "shampoo", "kartoffel", "schokolade", "hase",
            "erdbeer", "hüft")::contains;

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
    void theEdgesCoveringTheMostLettersWin() {
        Predicate<String> known = Set.of("trockens", "trocken", "shampoo")::contains;

        assertEquals(List.of("trocken", "shampoo"), InnerNames.of("Trockenshampoo", known).parts());
    }

    @Test
    void ofOverlappingEdgesAsLongTheEndWins() {
        Predicate<String> known = Set.of("zuck", "kerl")::contains;

        assertEquals(List.of("kerl"), InnerNames.of("Zuckerl", known).parts());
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
    void decomposedLettersAreOneWord() {
        assertEquals("hüft steak", InnerNames.of("Hüftsteak", KNOWN).name());
    }

    @Test
    void anEdgeNeedsFourLettersAndLeavesThree() {
        Predicate<String> known = Set.of("eier", "teak")::contains;

        assertEquals(List.of(), InnerNames.of("Eimer", known).parts());
        assertEquals(List.of(), InnerNames.of("Steak", known).parts());
        assertEquals(List.of("eier"), InnerNames.of("Eierbox", known).parts());
    }

    @Test
    void anElidedWordIsAskedAboutWithItsApostrophe() {
        Predicate<String> known = Set.of("poudre", "d'amande")::contains;

        assertEquals("poudre d'amande", InnerNames.of("Poudre d’amande", known).name());
    }

    @Test
    void aNameWithNothingKnownKeepsNothing() {
        var inner = InnerNames.of("Zauberpulver", KNOWN);

        assertEquals(List.of(), inner.parts());
        assertTrue(inner.changed());
    }
}
