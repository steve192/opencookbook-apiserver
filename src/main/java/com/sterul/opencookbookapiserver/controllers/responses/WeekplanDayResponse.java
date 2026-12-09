package com.sterul.opencookbookapiserver.controllers.responses;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.time.LocalDate;
import java.util.List;

@Data
public class WeekplanDayResponse {

    private LocalDate day;

    /** Which plan the day belongs to; null for the caller's own. */
    private String householdId;

    private String householdName;

    private List<MinimalRecipe> recipes = new ArrayList<>();


    @Setter
    @Getter
    public abstract static class MinimalRecipe {
        private final RecipeType type;

        /** The meal's id, kept across edits of the day. */
        private String id;
        private String title;
        private String titleImageUuid;

        protected MinimalRecipe(RecipeType type) {
            this.type = type;
        }

        public enum RecipeType {
            SIMPLE_RECIPE,
            NORMAL_RECIPE
        }
    }

    @Setter
    @Getter
    public static class SimpleRecipe extends MinimalRecipe {

        public SimpleRecipe() {
            super(RecipeType.SIMPLE_RECIPE);
        }
    }

    @Setter
    @Getter
    public static class NormalRecipe extends MinimalRecipe {

        private Long recipeId;
        private Integer servings;
        private LocalDate leftoverOf;

        public NormalRecipe() {
            super(RecipeType.NORMAL_RECIPE);
        }
    }

}
