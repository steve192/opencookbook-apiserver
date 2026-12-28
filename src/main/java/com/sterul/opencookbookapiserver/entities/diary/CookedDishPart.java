package com.sterul.opencookbookapiserver.entities.diary;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.SequenceGenerator;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** One pot of a dish. */
@Entity
@Data
@NoArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class CookedDishPart {

    @Id
    @SequenceGenerator(name = "cooked_dish_part_seq", sequenceName = "cooked_dish_part_seq", allocationSize = 1)
    @GeneratedValue(generator = "cooked_dish_part_seq")
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "cooked_dish_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    private CookedDish dish;

    /** From 0. */
    private int position;

    /** Empty for the first pot, which holds everything the others don't name. */
    @ElementCollection
    @CollectionTable(name = "cooked_dish_part_ingredient", joinColumns = @JoinColumn(name = "part_id"))
    @Column(name = "ingredient_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Set<Long> ingredientIds = new HashSet<>();

    /** Of the finished food without the pot; null where nobody weighed it. */
    private Float grams;

    @OneToMany(mappedBy = "part", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ServedPlate> plates = new ArrayList<>();

    /** A copy, as the stored collection only equals itself. */
    public Set<Long> ingredientIds() {
        return Set.copyOf(ingredientIds);
    }
}
