package com.sterul.opencookbookapiserver.entities.recipe;

import java.io.Serializable;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A day somebody cooked a recipe. */
@Entity
@IdClass(CookedRecipe.Key.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CookedRecipe {
    @Id
    private Long userId;
    @Id
    private Long recipeId;
    @Id
    private LocalDate cookedOn;

    public record Key(Long userId, Long recipeId, LocalDate cookedOn) implements Serializable {
    }
}
