package com.sterul.opencookbookapiserver.unit.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.entities.WeekplanDay;
import com.sterul.opencookbookapiserver.entities.WeekplanDayRecipe;

class WeekplanDayTest {

    @Test
    void aMealNamingOneOfTheDaysMealsKeepsItsIdAndAnyOtherIdGetsANewMeal() {
        var pasta = meal("pasta-id", "Pasta");
        var soup = meal("soup-id", "Suppe");
        var day = new WeekplanDay();
        day.setRecipes(new ArrayList<>(List.of(pasta, soup)));

        day.replaceMeals(List.of(WeekplanDayRecipe.simple("Pizza"), WeekplanDayRecipe.simple("Salat"),
                WeekplanDayRecipe.simple("Curry"), WeekplanDayRecipe.simple("Brot")),
                Arrays.asList("pasta-id", "foreign-id", "pasta-id", null));

        var meals = day.getRecipes();
        assertEquals(List.of("Pizza", "Salat", "Curry", "Brot"),
                meals.stream().map(WeekplanDayRecipe::getSimpleRecipeText).toList());
        assertSame(pasta, meals.get(0));
        assertEquals("pasta-id", meals.get(0).getId());
        assertNull(meals.get(1).getId());
        assertNull(meals.get(2).getId());
        assertNull(meals.get(3).getId());
    }

    private static WeekplanDayRecipe meal(String id, String title) {
        var meal = WeekplanDayRecipe.simple(title);
        meal.setId(id);
        return meal;
    }
}
