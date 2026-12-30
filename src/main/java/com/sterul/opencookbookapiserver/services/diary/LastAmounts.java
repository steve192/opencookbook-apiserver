package com.sterul.opencookbookapiserver.services.diary;

import java.util.List;
import java.util.function.Predicate;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.repositories.projections.EatenAmount;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsProduct;

/**
 * How much somebody weighed of something the last time they had it; null where they counted it, or never had it.
 *
 * @param eaten the latest first
 */
public record LastAmounts(List<EatenAmount> eaten) {

    public Float of(CatalogueFood food) {
        return last(entry -> food.getId().equals(entry.catalogueFoodId()), DiaryUnit.GRAM);
    }

    public Float of(DiaryProduct product) {
        return last(entry -> product.getId().equals(entry.productId())
                || product.getGtin() != null && product.getGtin().equals(entry.gtin()), product.getUnit());
    }

    public Float of(OpenFoodFactsProduct product) {
        return last(entry -> product.barcode().equals(entry.openFoodFactsBarcode()), product.unit());
    }

    private Float last(Predicate<EatenAmount> isOfIt, DiaryUnit unit) {
        return eaten.stream().filter(isOfIt).findFirst()
                .filter(entry -> entry.countedAs() == null && entry.unit() == unit).map(EatenAmount::amount).orElse(null);
    }
}
