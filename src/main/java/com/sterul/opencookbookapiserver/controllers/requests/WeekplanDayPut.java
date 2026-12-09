package com.sterul.opencookbookapiserver.controllers.requests;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Data
public class WeekplanDayPut {
    private List<@Valid Recipe> recipes;

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
    @JsonSubTypes({
            @JsonSubTypes.Type(value = SimpleRecipe.class, name = "SIMPLE_RECIPE"),
            @JsonSubTypes.Type(value = NormalRecipe.class, name = "NORMAL_RECIPE")
    })

    @Setter
    @Getter
    public abstract static class Recipe {
        private final RecipeType type;

        /** The meal's id as the day has it; null for a meal planned now. */
        @Size(max = 36)
        private String id;

        protected Recipe(RecipeType type) {
            this.type = type;
        }

        public enum RecipeType {
            SIMPLE_RECIPE,
            NORMAL_RECIPE
        }
    }

    @Setter
    @Getter
    public static class SimpleRecipe extends Recipe {

        private String title;

        SimpleRecipe() {
            super(RecipeType.SIMPLE_RECIPE);
        }
    }

    @Setter
    @Getter
    public static class NormalRecipe extends Recipe {

        @NotNull
        private Long recipeId;
        @Positive
        @Max(100)
        private Integer servings;
        private LocalDate leftoverOf;

        NormalRecipe() {
            super(RecipeType.NORMAL_RECIPE);
        }
    }
}
