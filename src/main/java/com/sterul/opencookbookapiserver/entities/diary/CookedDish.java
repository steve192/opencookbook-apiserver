package com.sterul.opencookbookapiserver.entities.diary;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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

/** A recipe as it was cooked on a day, for weighing portions of it. A household's members share theirs. */
@Entity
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

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Recipe recipe;

    @Column(nullable = false)
    private LocalDate cookedOn;

    private int servings;

    /** Its pots; the first one holds whatever has no pot of its own. */
    @OneToMany(mappedBy = "dish", cascade = CascadeType.ALL, orphanRemoval = true)
    // Created in order, so id order is theirs.
    @OrderBy("id")
    private List<CookedDishPart> parts = new ArrayList<>();

    /** Whether the same ingredients had pots of their own, so weights of one say something about the other. */
    public boolean isDividedLike(List<Set<Long>> ingredientIdsByPart) {
        return division().equals(ingredientIdsByPart);
    }

    /** Which ingredients each pot names; none for the first. */
    public List<Set<Long>> division() {
        return parts.stream().map(CookedDishPart::ingredientIds).toList();
    }
}
