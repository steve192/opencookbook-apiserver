package com.sterul.opencookbookapiserver.entities.catalogue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sterul.opencookbookapiserver.entities.AuditableEntity;
import com.sterul.opencookbookapiserver.entities.nutrition.NutrientValues;
import com.sterul.opencookbookapiserver.entities.recipe.Diet;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Reference food ingredients link to. DATASET foods are read-only; CUSTOM foods belong to administrators.
 * A variant is a prepared form of its base ("boiled potato"); names belong to bases.
 */
@Entity
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@ToString(onlyExplicitlyIncluded = true)
public class CatalogueFood extends AuditableEntity {

    @Id
    @SequenceGenerator(name = "catalogue_food_seq", sequenceName = "catalogue_food_seq", allocationSize = 1)
    @GeneratedValue(generator = "catalogue_food_seq")
    @EqualsAndHashCode.Include
    @ToString.Include
    private Long id;

    /** Stable across releases: "bls-K110100", "fdc-321358", "cookpal-mirin", "custom-...", "legacy-...". */
    @Column(nullable = false, unique = true)
    @ToString.Include
    private String catalogueKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Origin origin;

    @ManyToOne(fetch = FetchType.LAZY)
    private CatalogueFood variantOf;

    /** No longer shipped; kept so existing links survive. */
    private boolean retired;

    @Enumerated(EnumType.STRING)
    private SourceType sourceType;

    private String sourceCode;

    private String sourceName;

    /** Contributes next to nothing (water, salt, spices): a missing amount does not matter. */
    private boolean negligible;

    /** On the recipe's scale, since a recipe's diet is its strictest food's. Null only for unclassified custom foods. */
    @Enumerated(EnumType.STRING)
    private Diet dietClass;

    /** An administrator's correction survives the next dataset release; the dataset's own does not. */
    @Enumerated(EnumType.STRING)
    private DietClassOrigin dietClassOrigin;

    /** Null for custom foods nobody placed. */
    @Enumerated(EnumType.STRING)
    private Aisle aisle;

    /** An icon name the app bundles, Fluent Emoji or CookPal's own; null shows the aisle's icon. */
    private String icon;

    @Column(name = "density_g_per_ml")
    private Float densityGPerMl;

    @Embedded
    @Builder.Default
    private NutrientValues nutrients = new NutrientValues();

    @ElementCollection
    @CollectionTable(name = "catalogue_food_name", joinColumns = @JoinColumn(name = "catalogue_food_id"))
    @Builder.Default
    private List<CatalogueFoodName> names = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "catalogue_food_state", joinColumns = @JoinColumn(name = "catalogue_food_id"))
    @Column(name = "state_key")
    @Builder.Default
    private Set<String> states = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "catalogue_food_portion", joinColumns = @JoinColumn(name = "catalogue_food_id"))
    @Builder.Default
    private List<CatalogueFoodPortion> portions = new ArrayList<>();

    /** Per 100 g, from the sources like the nutrients, but kept out of nutrition totals. */
    @Column(name = "water_g_per_100g")
    private Float waterGPer100g;

    /** Per language its display name, languages in alphabetical order. */
    public SortedMap<String, String> displayNames() {
        var displayNames = new TreeMap<String, String>();
        names.stream().filter(CatalogueFoodName::isDisplay)
                .forEach(name -> displayNames.putIfAbsent(name.getLanguageIsoCode(), name.getName()));
        return displayNames;
    }

    /** Falls back to any display name. */
    public Optional<String> displayName(String languageIsoCode) {
        var displayNames = displayNames();
        return Optional.ofNullable(languageIsoCode).map(displayNames::get)
                .or(() -> displayNames.values().stream().findFirst());
    }

    /** The food itself for a base: a variant stands for it, so finding one preparation finds the others. */
    public CatalogueFood base() {
        return variantOf == null ? this : variantOf;
    }

    /** Its own, else its base's. */
    public Float densityOrOfBase() {
        return densityGPerMl != null || variantOf == null ? densityGPerMl : variantOf.getDensityGPerMl();
    }

    /** Its own, and its base's for units it has none for. */
    public List<CatalogueFoodPortion> portionsWithBase() {
        if (variantOf == null) {
            return portions;
        }
        var units = portions.stream().map(CatalogueFoodPortion::getUnitKey).collect(Collectors.toSet());
        return Stream.concat(portions.stream(), variantOf.getPortions().stream().filter(portion -> !units.contains(portion.getUnitKey()))).toList();
    }

    /** Variants are shown with their base's icon. */
    public String shoppingIcon() {
        return icon == null && variantOf != null ? variantOf.getIcon() : icon;
    }

    public boolean isReadOnly() {
        return origin == Origin.DATASET;
    }

    public enum Origin {
        DATASET, CUSTOM
    }

    public enum DietClassOrigin {
        DATASET, ADMIN
    }

    /** Leaves an administrator's decision alone, the way an import leaves their names alone. */
    public void applyDatasetDietClass(Diet shipped) {
        if (dietClassOrigin != DietClassOrigin.ADMIN) {
            classify(shipped, DietClassOrigin.DATASET);
        }
    }

    public void classifyByAdmin(Diet corrected) {
        classify(corrected, DietClassOrigin.ADMIN);
    }

    private void classify(Diet diet, DietClassOrigin origin) {
        dietClass = diet;
        dietClassOrigin = diet == null ? null : origin;
    }

    public enum SourceType {
        BLS, FDC, COOKPAL
    }
}
