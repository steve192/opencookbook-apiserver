package com.sterul.opencookbookapiserver.entities.recipe;

import java.io.Serializable;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One of the recipes somebody likes best, their own or somebody else's. */
@Entity
@IdClass(FavouriteRecipe.Key.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FavouriteRecipe {
    @Id
    private Long userId;
    @Id
    private Long recipeId;

    public record Key(Long userId, Long recipeId) implements Serializable {
    }
}
