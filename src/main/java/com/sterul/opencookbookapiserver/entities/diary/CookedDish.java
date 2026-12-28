package com.sterul.opencookbookapiserver.entities.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.ScopedEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.SequenceGenerator;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** What was cooked on a day, after a recipe or without one. A household's members share theirs. */
@Entity
// Somebody adding it to their diary must not write back a name somebody else just changed.
@DynamicUpdate
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class CookedDish extends AuditableEntity implements ScopedEntity {

    @Id
    @SequenceGenerator(name = "cooked_dish_seq", sequenceName = "cooked_dish_seq", allocationSize = 1)
    @GeneratedValue(generator = "cooked_dish_seq")
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CookpalUser owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Household household;

    /** Null for a dish cooked without one. */
    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Recipe recipe;

    /** Only without a recipe; empty where nobody gave it a name. */
    private String title;

    @Column(nullable = false)
    private LocalDate cookedOn;

    private int servings;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DishState state = DishState.FINISHED;

    /** When somebody first ate from it; null for a dish nobody tracked while cooking. */
    private LocalDate finishedOn;

    /** Kept on purpose: for the recipe's next time, or as a recipe where there was none. */
    private boolean remembered;

    /** The meal of the week plan that says no more than a name. */
    private String plannedMealId;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private KitchenPot pot;

    /** What went in; empty for a recipe cooked as written. */
    @OneToMany(mappedBy = "dish", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position, id")
    @BatchSize(size = 50)
    private List<DishIngredient> ingredients = new ArrayList<>();

    /** Its pots; the first one holds whatever has no pot of its own. */
    @OneToMany(mappedBy = "dish", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<CookedDishPart> parts = new ArrayList<>();

    /** Its recipe's name or its own, which may be empty. */
    public String name() {
        return recipe == null ? title : recipe.getTitle();
    }

    public boolean isCookedAsWritten() {
        return recipe != null && ingredients.isEmpty();
    }

    /** How often its recipe was cooked, by the servings. */
    public double timesTheRecipe() {
        return (double) servings / recipe.writtenServings();
    }

    public List<DishIngredient> usedIngredients() {
        return ingredients.stream().filter(line -> !line.isLeftOut()).toList();
    }

    public void add(DishIngredient line) {
        line.setDish(this);
        line.setPosition(ingredients.isEmpty() ? 0 : ingredients.getLast().getPosition() + 1);
        ingredients.add(line);
    }

    /** From now on it is over, and offered for a few more days. */
    public void eatenFrom(LocalDate day) {
        if (state != DishState.FINISHED) {
            state = DishState.FINISHED;
            finishedOn = day;
        }
    }

    /** Whether the same ingredients had pots of their own, so weights of one say something about the other. */
    public boolean isDividedLike(List<Set<Long>> ingredientIdsByPart) {
        return division().equals(ingredientIdsByPart);
    }

    /** Which ingredients each pot names; none for the first. */
    public List<Set<Long>> division() {
        return parts.stream().map(CookedDishPart::ingredientIds).toList();
    }
}
