package com.sterul.opencookbookapiserver.repositories.projections;

import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.entities.diary.PortionKind;

/** @param gtin of the product, whoever's entry it was */
public record EatenAmount(Long catalogueFoodId, Long productId, String gtin, String openFoodFactsBarcode, Float amount, DiaryUnit unit,
        PortionKind countedAs) {
}
