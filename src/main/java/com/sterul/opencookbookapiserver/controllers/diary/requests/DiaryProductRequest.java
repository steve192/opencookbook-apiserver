package com.sterul.opencookbookapiserver.controllers.diary.requests;

import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.web.accept.SemanticApiVersionParser.Version;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.services.diary.DiaryProductService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Either linked to a plain food, whose values it then has, or with the values on its label.
 *
 * @param brand       left out where nobody said
 * @param packageSize read from apps up to level 10; newer ones send it with the portion size
 * @param nutrients   per 100 of the unit; fibre is the only one a label may leave out
 */
public record DiaryProductRequest(
        @Size(max = DiaryProduct.MAX_BRAND_LENGTH) String brand,
        @NotBlank @Size(max = 120) String name,
        @Positive @Max(100_000) Float packageSize,
        @NotNull DiaryUnit unit,
        Long catalogueFoodId,
        @Valid Nutrients nutrients) {

    private static final float PURE_FAT_KCAL = 900;
    private static final float WHOLE = 100;

    @AssertTrue
    @JsonIgnore
    public boolean isPerWeightOrVolume() {
        return unit != DiaryUnit.SERVING;
    }

    @AssertTrue
    @JsonIgnore
    public boolean isLinkedOrLabelled() {
        return (catalogueFoodId == null) != (nutrients == null);
    }

    @AssertTrue
    @JsonIgnore
    public boolean isLabelComplete() {
        return nutrients == null || Stream.of(nutrients.energyKcal(), nutrients.fat(), nutrients.saturatedFat(),
                nutrients.carbohydrates(), nutrients.sugar(), nutrients.protein(), nutrients.salt()).allMatch(Objects::nonNull);
    }

    /** What no label can say, so somebody mistyped. A litre may weigh more than a kilogram; 100 g hold 100 g at most. */
    @AssertTrue
    @JsonIgnore
    public boolean isLabelPossible() {
        return nutrients == null || !isLabelComplete() || nutrients.energyKcal() <= PURE_FAT_KCAL
                && nutrients.saturatedFat() <= nutrients.fat()
                && nutrients.sugar() <= nutrients.carbohydrates()
                && (unit != DiaryUnit.GRAM || grams() <= WHOLE);
    }

    private float grams() {
        return nutrients.fat() + nutrients.carbohydrates() + nutrients.protein() + nutrients.salt()
                + (nutrients.fibre() == null ? 0 : nutrients.fibre());
    }

    public DiaryProductService.Description toDescription(Version client) {
        return new DiaryProductService.Description(brand, ApiLevel.atMost(client, ApiLevel.L8), name, packageSize,
                !ApiLevel.atMost(client, ApiLevel.L10), unit, catalogueFoodId,
                nutrients == null ? null : nutrients.toValues());
    }
}
