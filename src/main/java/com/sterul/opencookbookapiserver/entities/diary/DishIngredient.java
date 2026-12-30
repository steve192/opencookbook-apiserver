package com.sterul.opencookbookapiserver.entities.diary;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Something that went into a dish, for the servings it was cooked for. */
@Entity
@Table(name = "cooked_dish_ingredient")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class DishIngredient extends AuditableEntity {

    /** Chosen by the app for what it adds, so sending it again changes nothing. */
    @Id
    @Column(length = 36)
    @EqualsAndHashCode.Include
    private String id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "cooked_dish_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    private CookedDish dish;

    /** From 0. */
    private int position;

    @ManyToOne(optional = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Ingredient ingredient;

    private Float amount;

    private String unit;

    @Column(length = 500, nullable = false)
    private String note = "";

    /** What the note was written for: "about 1 kg" beside two pieces is of two. */
    private Float noteAmount;

    /** The product that was used; null where the ingredient's average values count. */
    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "diary_food_id")
    private DiaryProduct product;

    /** Or the one of Open Food Facts; never both. */
    @Embedded
    private UsedOpenFoodFactsProduct openFoodFactsProduct;

    /** The recipe's ingredient it stands for, whatever was used instead; null for an added one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Ingredient recipeIngredient;

    /** The step it was added in, from 0; null for the recipe's own. */
    private Integer step;

    private boolean leftOut;

    /** Null where the ingredient's average values count. */
    public PackagedProduct usedProduct() {
        return product == null ? openFoodFactsProduct : product;
    }

    /** The same, in another dish cooked for more or fewer. */
    public DishIngredient scaledBy(double factor) {
        var copy = new DishIngredient();
        copy.ingredient = ingredient;
        copy.amount = amount == null ? null : (float) (amount * factor);
        copy.unit = unit;
        copy.note = note;
        copy.noteAmount = noteAmount;
        copy.product = product;
        copy.openFoodFactsProduct = openFoodFactsProduct;
        copy.recipeIngredient = recipeIngredient;
        copy.step = step;
        copy.leftOut = leftOut;
        return copy;
    }

    /** What a recipe says, as written. */
    public static DishIngredient of(IngredientNeed need) {
        var line = new DishIngredient();
        line.ingredient = need.getIngredient();
        line.amount = need.getAmount();
        line.unit = need.getUnit();
        line.note = need.getNote();
        line.noteAmount = need.getAmount();
        line.recipeIngredient = need.getIngredient();
        return line;
    }

    public IngredientNeed asNeed() {
        return IngredientNeed.builder().ingredient(ingredient).amount(amount).unit(unit).note(note).build();
    }
}
