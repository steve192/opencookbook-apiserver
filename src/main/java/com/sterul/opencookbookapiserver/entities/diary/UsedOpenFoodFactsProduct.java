package com.sterul.opencookbookapiserver.entities.diary;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An Open Food Facts product that went into a dish, as it was then. Nobody else gets to choose it from here. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UsedOpenFoodFactsProduct implements PackagedProduct {

    @Column(name = "open_food_facts_barcode", length = 13)
    private String barcode;

    @Column(name = "open_food_facts_name", length = 251)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "open_food_facts_unit", length = 16)
    private DiaryUnit unit;

    @Column(name = "open_food_facts_package_size")
    private Float packageSize;

    @Embedded
    private NutrientValues ownNutrients;

    @Override
    public String fullName() {
        return name;
    }

    @Override
    public CatalogueFood getCatalogueFood() {
        return null;
    }

    @Override
    public NutrientValues nutrients() {
        return ownNutrients;
    }
}
