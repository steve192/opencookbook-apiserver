package com.sterul.opencookbookapiserver.entities.diary;

import java.time.LocalDate;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** Something somebody ate. Its values are its own, so changing a recipe or product later leaves the past alone. */
@Entity
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class DiaryEntry extends AuditableEntity {

    /** Chosen by the app, so sending an entry again changes nothing. */
    @Id
    @Column(length = 36)
    @EqualsAndHashCode.Include
    private String id;

    @Column(nullable = false)
    private Long userId;

    /** The eater's own calendar day. */
    @Column(nullable = false)
    private LocalDate eatenOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DiaryMeal meal;

    @Column(nullable = false)
    private String name;

    /** Null, like the unit, where only the calories are known. */
    private Float amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private DiaryUnit unit;

    /** Three slices, of which the amount says what they weigh. Null, like what they are, for something weighed. */
    @Column(name = "piece_count")
    private Float count;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private PortionKind countedAs;

    /** Of the whole amount; all but the energy may be unknown. */
    @Embedded
    private NutrientValues nutrients;

    // Where it came from, as long as that exists.

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CookedDish dish;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Recipe recipe;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private CatalogueFood catalogueFood;

    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JoinColumn(name = "diary_food_id")
    private DiaryProduct product;

    /** Of the Open Food Facts product it was, which may be gone from there by now. */
    @Column(length = 13)
    private String openFoodFactsBarcode;

    /** The meal of the week plan it was, so the app no longer offers that one. */
    private String plannedMealId;
}
