package com.sterul.opencookbookapiserver.entities.diary;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A food that is the same whoever sells it, like an onion or salt. */
@Entity
@Getter
@NoArgsConstructor
public class UnbrandedFood {

    @Id
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "catalogue_food_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CatalogueFood food;

    public UnbrandedFood(CatalogueFood food) {
        this.food = food;
    }
}
