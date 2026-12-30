package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.time.LocalDate;

import org.springframework.web.accept.SemanticApiVersionParser.Version;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryMeal;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.services.diary.Barcode;
import com.sterul.opencookbookapiserver.services.diary.DiaryEntryService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * @param amount    null, like the unit, where only the calories are known
 * @param count     how many of what countedAs says the amount is; left out for something weighed
 * @param nutrients of the whole amount, as the app showed them
 * @param dishId    left out, the entry keeps the dish it has
 */
public record DiaryEntryRequest(
        @NotNull LocalDate day,
        @NotNull DiaryMeal meal,
        @NotBlank @Size(max = 255) String name,
        @Positive @Max(100_000) Float amount,
        DiaryUnit unit,
        @Positive @Max(100_000) Float count,
        PortionKind countedAs,
        @NotNull @Valid Nutrients nutrients,
        Long recipeId,
        Long catalogueFoodId,
        Long diaryFoodId,
        @Pattern(regexp = Barcode.STORED) String openFoodFactsBarcode,
        @Size(max = 255) String plannedMealId,
        Long dishId) {

    private static final float MOST_KCAL = 20_000;

    @AssertTrue
    @JsonIgnore
    public boolean isAmountWithUnit() {
        return (amount == null) == (unit == null);
    }

    @AssertTrue
    @JsonIgnore
    public boolean isCountOfSomething() {
        return count == null ? countedAs == null : amount != null && countedAs != null && countedAs != PortionKind.WEIGHED;
    }

    @AssertTrue
    @JsonIgnore
    public boolean isEnergyPlausible() {
        return nutrients == null || nutrients.energyKcal() != null && nutrients.energyKcal() <= MOST_KCAL;
    }

    @AssertTrue
    @JsonIgnore
    public boolean isOneProductAtMost() {
        return diaryFoodId == null || openFoodFactsBarcode == null;
    }

    public DiaryEntryService.Eaten toEaten(Version client) {
        // Apps up to level 10 send back the count they got, whatever they did to the amount.
        var canCount = !ApiLevel.atMost(client, ApiLevel.L10);
        return new DiaryEntryService.Eaten(day, meal, name, amount, unit, canCount ? count : null, canCount ? countedAs : null, !canCount, nutrients.toValues(),
                recipeId, catalogueFoodId, diaryFoodId, openFoodFactsBarcode, plannedMealId, dishId);
    }
}
