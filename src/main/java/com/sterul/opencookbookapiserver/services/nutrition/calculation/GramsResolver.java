package com.sterul.opencookbookapiserver.services.nutrition.calculation;

import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFoodPortion;
import com.sterul.opencookbookapiserver.entities.diary.PackagedProduct;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;
import com.sterul.opencookbookapiserver.services.catalogue.UnitLexicon;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDataset;
import com.sterul.opencookbookapiserver.services.ingredients.StatedSizes;

/**
 * Converts a line's amount and unit into grams of its food. Variants without own portions or density use
 * their base's; a line without a unit counts pieces.
 */
@Component
public class GramsResolver {

    private static final double WATER_DENSITY = 1.0;

    private final UnitLexicon unitLexicon;
    private final StatedSizes statedSizes;

    public GramsResolver(UnitLexicon unitLexicon, StatedSizes statedSizes) {
        this.unitLexicon = unitLexicon;
        this.statedSizes = statedSizes;
    }

    /**
     * @param note the line's note, which may state the size of a piece ("400 g")
     * @param ownPortions the owner's piece weights in grams, by unit key
     */
    public AmountInGrams resolve(Float amount, String unitWord, String note, CatalogueFood food, Map<String, Float> ownPortions) {
        var unit = unitLexicon.resolveLineUnit(unitWord);
        if (unit.isEmpty()) {
            return AmountInGrams.unresolved(LineStatus.UNIT_UNKNOWN);
        }
        return switch (unit.get().kind()) {
            case PINCH -> AmountInGrams.resolved(count(amount) * unit.get().grams(), EnumSet.of(LineFlag.PINCH));
            case VAGUE -> AmountInGrams.unresolved(LineStatus.NO_AMOUNT);
            case MASS -> amount == null ? AmountInGrams.unresolved(LineStatus.NO_AMOUNT) : mass(amount, unit.get());
            case VOLUME -> amount == null ? AmountInGrams.unresolved(LineStatus.NO_AMOUNT) : volume(amount, unit.get(), food);
            case COUNT -> amount == null ? AmountInGrams.unresolved(LineStatus.NO_AMOUNT) : pieces(amount, unit.get(), note, food, ownPortions);
        };
    }

    /** What a slice of a product holds, or a can or pack of it, as far as the product says. */
    Optional<Float> sizeOfOne(String unitWord, PackagedProduct product) {
        return unitLexicon.resolveLineUnit(unitWord).flatMap(unit -> {
            var portion = product.getPortion();
            if (portion != null && PortionKind.ofUnitKey(unit.key()).filter(portion.getKind()::equals).isPresent()) {
                return Optional.of(portion.getAmount());
            }
            return Optional.ofNullable(unit.isContainer() || unit.packaging() ? product.getPackageSize() : null);
        });
    }

    /** An amount of an ingredient in grams, through its food where it is linked; empty where it cannot be weighed. */
    public Optional<Double> gramsOf(Float amount, String unitWord, String note, Ingredient ingredient) {
        if (amount == null || ingredient == null) {
            return Optional.empty();
        }
        var food = ingredient.getCatalogueFood();
        if (food == null) {
            return weightWithoutFood(amount, unitWord);
        }
        var resolved = resolve(amount, unitWord, note, food, ingredient.getPortionOverrides());
        return resolved.status() == LineStatus.RESOLVED ? Optional.ofNullable(resolved.grams()) : Optional.empty();
    }

    /** Grams independent of the food (mass, volume as water, pinch); empty otherwise. */
    public Optional<Double> weightWithoutFood(Float amount, String unitWord) {
        return unitLexicon.resolveLineUnit(unitWord).flatMap(unit -> switch (unit.kind()) {
            case MASS -> amount == null ? Optional.<Double>empty() : Optional.of((double) amount * unit.grams());
            case VOLUME -> amount == null ? Optional.<Double>empty() : Optional.of(amount * unit.millilitres() * WATER_DENSITY);
            case PINCH -> Optional.of(count(amount) * unit.grams());
            case COUNT, VAGUE -> Optional.<Double>empty();
        });
    }

    private static AmountInGrams mass(float amount, CatalogueDataset.Unit unit) {
        return AmountInGrams.resolved(amount * unit.grams(), EnumSet.noneOf(LineFlag.class));
    }

    private static AmountInGrams volume(float amount, CatalogueDataset.Unit unit, CatalogueFood food) {
        return millilitres(amount * unit.millilitres(), food);
    }

    private static AmountInGrams millilitres(double millilitres, CatalogueFood food) {
        var density = food.densityOrOfBase();
        return density == null
                ? AmountInGrams.resolved(millilitres * WATER_DENSITY, EnumSet.of(LineFlag.VOLUME_WITHOUT_DENSITY))
                : AmountInGrams.resolved(millilitres * density, EnumSet.noneOf(LineFlag.class));
    }

    /**
     * Order: the size the line states, unless beside a container (a can's label counts the liquid a recipe
     * drains off); the owner's weight, the food's portion, its scaled ordinary portion; a container's stated size,
     * its typical content.
     */
    private AmountInGrams pieces(float amount, CatalogueDataset.Unit unit, String note, CatalogueFood food,
            Map<String, Float> ownPortions) {
        var factor = unit.sizeOf() == null ? 1 : unit.factor();
        var ordinaryUnit = unit.sizeOf() == null ? unit : unitLexicon.unit(unit.sizeOf()).orElseThrow();
        var stated = statedSizes.in(note).map(size -> stated(amount, size, ordinaryUnit, food));
        if (stated.isPresent() && !ordinaryUnit.isContainer()) {
            return stated.get();
        }
        if (ownPortions.containsKey(unit.key())) {
            return AmountInGrams.byOwnPortion(amount * ownPortions.get(unit.key()));
        }
        if (unit.sizeOf() != null && ownPortions.containsKey(unit.sizeOf())) {
            return AmountInGrams.byOwnPortion(amount * factor * ownPortions.get(unit.sizeOf()));
        }
        var portion = portion(food, unit.key());
        if (portion.isPresent()) {
            return AmountInGrams.resolved(amount * portion.get().getGrams(), portionFlags(portion.get()));
        }
        if (unit.sizeOf() != null) {
            var ordinary = portion(food, unit.sizeOf());
            if (ordinary.isPresent()) {
                var flags = portionFlags(ordinary.get());
                flags.add(LineFlag.SIZE_SCALED_PORTION);
                return AmountInGrams.resolved(amount * factor * ordinary.get().getGrams(), flags);
            }
        }
        return stated.or(() -> typicalContent(ordinaryUnit, food)
                        .map(content -> {
                            var flags = EnumSet.of(LineFlag.TYPICAL_CONTAINER_SIZE);
                            flags.addAll(content.flags());
                            return AmountInGrams.resolved(amount * factor * content.grams(), flags);
                        }))
                .orElseGet(() -> AmountInGrams.unresolved(LineStatus.NO_PORTION));
    }

    private static AmountInGrams stated(float amount, StatedSizes.StatedSize size, CatalogueDataset.Unit ordinaryUnit,
            CatalogueFood food) {
        // Unless said otherwise, a size beside pieces is all of them: "2 Süßkartoffeln (ca. 1 kg)".
        var total = size.perPiece() || ordinaryUnit.packaging() ? amount * size.amount() : size.amount();
        return size.unit().kind() == CatalogueDataset.UnitKind.MASS
                ? mass(total, size.unit())
                : volume(total, size.unit(), food);
    }

    private static Optional<AmountInGrams> typicalContent(CatalogueDataset.Unit container, CatalogueFood food) {
        if (container.typicalGrams() != null) {
            return Optional.of(AmountInGrams.resolved(container.typicalGrams(), EnumSet.noneOf(LineFlag.class)));
        }
        if (container.typicalMillilitres() != null) {
            return Optional.of(millilitres(container.typicalMillilitres(), food));
        }
        return Optional.empty();
    }

    private static Optional<CatalogueFoodPortion> portion(CatalogueFood food, String unitKey) {
        var own = food.getPortions().stream().filter(portion -> portion.getUnitKey().equals(unitKey)).findFirst();
        return own.isPresent() || food.getVariantOf() == null ? own : portion(food.getVariantOf(), unitKey);
    }

    private static EnumSet<LineFlag> portionFlags(CatalogueFoodPortion portion) {
        return portion.getOrigin() == CatalogueFoodPortion.Origin.ESTIMATED
                ? EnumSet.of(LineFlag.ESTIMATED_PORTION) : EnumSet.noneOf(LineFlag.class);
    }

    /** "Prise Salz" without an amount is one pinch. */
    private static double count(Float amount) {
        return amount == null ? 1 : amount;
    }
}
