package com.sterul.opencookbookapiserver.unit.entities.shopping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.shopping.ItemSource;
import com.sterul.opencookbookapiserver.entities.shopping.ItemStatus;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingItem;

class ShoppingItemMealRemovalTest {

    private static final String LASAGNE = "11111111-1111-1111-1111-111111111111";
    private static final String PIZZA = "22222222-2222-2222-2222-222222222222";
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    void anItemForTheMealAloneIsLeftWithNothing() {
        var rest = item("500 g", meal(LASAGNE, "500 g")).without(LASAGNE).orElseThrow();

        assertTrue(rest.isNothingLeft());
    }

    @Test
    void aSharedItemKeepsWhatTheOtherMealAskedFor() {
        var rest = item("200 g + 500 g", meal(LASAGNE, "200 g"), meal(PIZZA, "500 g")).without(LASAGNE)
                .orElseThrow();

        assertEquals("500 g", rest.spec());
        assertEquals(List.of(meal(PIZZA, "500 g")), rest.sources());
    }

    @Test
    void aSumOfTwoMealsIsLeftUntouched() {
        assertTrue(item("700 g", meal(LASAGNE, "200 g"), meal(PIZZA, "500 g")).without(LASAGNE).isEmpty());
    }

    @Test
    void anAmountEditedByHandIsLeftUntouched() {
        assertTrue(item("300 g", meal(LASAGNE, "200 g")).without(LASAGNE).isEmpty());
    }

    @Test
    void whatWasAddedByHandStays() {
        var rest = item("200 ml + 1 l", meal(LASAGNE, "200 ml")).without(LASAGNE).orElseThrow();

        assertEquals("1 l", rest.spec());
        assertTrue(rest.sources().isEmpty());
    }

    @Test
    void aMealWithoutAnAmountOnlyLeavesTheSources() {
        var rest = item("1 TL", meal(LASAGNE, null), meal(PIZZA, "1 TL")).without(LASAGNE).orElseThrow();

        assertEquals("1 TL", rest.spec());
        assertEquals(List.of(meal(PIZZA, "1 TL")), rest.sources());
    }

    @Test
    void aMealImportedTwiceIsTakenBackTwice() {
        var rest = item("200 g + 200 g", meal(LASAGNE, "200 g"), meal(LASAGNE, "200 g")).without(LASAGNE)
                .orElseThrow();

        assertTrue(rest.isNothingLeft());
    }

    @Test
    void anItemNotForTheMealIsLeftUntouched() {
        assertTrue(item("500 g", meal(PIZZA, "500 g")).without(LASAGNE).isEmpty());
    }

    @Test
    void aTickUndoneAtOnceKeepsItsMeals() {
        var item = item("500 g", meal(LASAGNE, "500 g"));
        item.buy(NOW);

        item.takeBack(null, List.of(), NOW.plusSeconds(10));

        assertEquals("500 g", item.getSpec());
        assertEquals(List.of(meal(LASAGNE, "500 g")), item.getSources());
        assertTrue(item.without(LASAGNE).orElseThrow().isNothingLeft());
    }

    @Test
    void anItemAskedForAgainRightAfterTheTickKeepsTheFirstMealsPart() {
        var item = item("500 g", meal(LASAGNE, "500 g"));
        item.buy(NOW);

        item.takeBack("300 g", List.of(meal(PIZZA, "300 g")), NOW.plusSeconds(10));

        assertEquals("500 g + 300 g", item.getSpec());
        assertEquals("300 g", item.without(LASAGNE).orElseThrow().spec());
    }

    @Test
    void anItemPutBackLaterIsNoLongerTheMeals() {
        var item = item("500 g", meal(LASAGNE, "500 g"));
        item.buy(NOW);

        item.reactivate(null, List.of(), NOW.plusSeconds(600));

        assertTrue(item.getSources().isEmpty());
        assertNull(item.getSpec());
    }

    private static ItemSource meal(String mealId, String spec) {
        return new ItemSource(mealId.equals(LASAGNE) ? "Lasagne" : "Pizza", LocalDate.of(2026, 12, 1), mealId, spec);
    }

    private static ShoppingItem item(String spec, ItemSource... sources) {
        return ShoppingItem.builder().id("item").name("Mehl").nameKey("mehl").spec(spec).status(ItemStatus.ACTIVE)
                .addedAt(NOW).listedAt(NOW).sources(new ArrayList<>(List.of(sources))).build();
    }
}
