package com.sterul.opencookbookapiserver.entities.diary;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * What the diary knows beyond the catalogue: a scanned product, or a food somebody made themselves. Either linked to
 * a catalogue food, whose values it then has, or with values of its own.
 */
@Entity
@Table(name = "diary_food")
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
public class DiaryProduct extends AuditableEntity implements PackagedProduct {

    public static final int MAX_BRAND_LENGTH = 60;

    @Id
    @SequenceGenerator(name = "diary_food_seq", sequenceName = "diary_food_seq", allocationSize = 1)
    @GeneratedValue(generator = "diary_food_seq")
    @EqualsAndHashCode.Include
    private Long id;

    /** Null for a food without a barcode. */
    @Column(length = 13)
    private String gtin;

    /** Null: shared with everybody. */
    @ManyToOne(fetch = FetchType.LAZY)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private CookpalUser owner;

    /** Null where nobody said. */
    @Column(length = MAX_BRAND_LENGTH)
    private String brand;

    @Column(nullable = false, length = 120)
    private String name;

    /** In {@link #unit}; null where nobody said. */
    @Setter(AccessLevel.NONE)
    private Float packageSize;

    /** Null where nobody said. */
    @Embedded
    @Setter(AccessLevel.NONE)
    private PortionSize portion;

    /** What the values are for 100 of: GRAM or MILLILITRE. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DiaryUnit unit;

    @ManyToOne(fetch = FetchType.LAZY)
    private CatalogueFood catalogueFood;

    /** Null for a linked food. */
    @Embedded
    private NutrientValues ownNutrients;

    public boolean isShared() {
        return owner == null;
    }

    @Override
    public String fullName() {
        return brand == null ? name : brand + " " + name;
    }

    @Override
    public NutrientValues nutrients() {
        return catalogueFood == null ? ownNutrients : ofCatalogue(catalogueFood, unit);
    }

    /** Per 100 g, or per 100 ml by the food's density; a food without one weighs what water weighs. */
    private static NutrientValues ofCatalogue(CatalogueFood food, DiaryUnit unit) {
        var density = food.getDensityGPerMl();
        return unit == DiaryUnit.MILLILITRE && density != null
                ? food.getNutrients().scaledBy(density)
                : food.getNutrients();
    }

    /** The sizes only make sense in the unit they were said in. */
    public void setUnit(DiaryUnit unit) {
        if (this.unit != unit) {
            this.unit = unit;
            setSizes(null, null);
        }
    }

    /** Nobody can have a whole package of unknown size. */
    public void setSizes(Float packageSize, PortionSize portion) {
        this.packageSize = packageSize;
        this.portion = packageSize == null && portion != null && portion.getKind() == PortionKind.PACKAGE ? null : portion;
    }

    /** Everything but whose it is and its sizes. */
    public void describeLike(DiaryProduct other) {
        brand = other.brand;
        name = other.name;
        setUnit(other.unit);
        catalogueFood = other.catalogueFood;
        ownNutrients = other.ownNutrients;
    }
}
