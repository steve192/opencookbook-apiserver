package com.sterul.opencookbookapiserver.unit.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.PlannedMeal;
import com.sterul.opencookbookapiserver.entities.WeekplanDay;

class WeekplanDayTest {

    @Test
    void aMealNamingOneOfTheDaysMealsKeepsItsIdAndAnyOtherIdGetsANewMeal() {
        var pasta = meal("pasta-id", "Pasta");
        var soup = meal("soup-id", "Suppe");
        var day = new WeekplanDay();
        day.setMeals(new ArrayList<>(List.of(pasta, soup)));

        day.replaceMeals(List.of(PlannedMeal.simple("Pizza"), PlannedMeal.simple("Salat"),
                PlannedMeal.simple("Curry"), PlannedMeal.simple("Brot")),
                Arrays.asList("pasta-id", "foreign-id", "pasta-id", null));

        var meals = day.getMeals();
        assertEquals(List.of("Pizza", "Salat", "Curry", "Brot"),
                meals.stream().map(PlannedMeal::getSimpleRecipeText).toList());
        assertSame(pasta, meals.get(0));
        assertEquals("pasta-id", meals.get(0).getId());
        assertNull(meals.get(1).getId());
        assertNull(meals.get(2).getId());
        assertNull(meals.get(3).getId());
    }

    private static PlannedMeal meal(String id, String title) {
        var meal = PlannedMeal.simple(title);
        meal.setId(id);
        return meal;
    }
}
