package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.controllers.responses.Nutrients;
import com.sterul.opencookbookapiserver.services.diary.ProductSharing;

/** @param confirmations how many households have to enter the same before everybody sees it */
public record AdminDiaryFoodsResponse(int confirmations, List<Product> products) {

    /**
     * @param linkedFood what it is linked to; null for one with values of its own
     * @param households how many entered the same; 0 once it is shared
     */
    public record Product(Long id, String barcode, String name, AdminFoodReference linkedFood, Nutrients nutrients,
            ProductSharing.Progress progress, int households) {

        public static Product of(ProductSharing.Product product) {
            var food = product.food();
            return new Product(food.getId(), food.getGtin(), food.getName(),
                    food.getCatalogueFood() == null ? null : AdminFoodReference.of(food.getCatalogueFood()),
                    Nutrients.of(food.nutrients()), product.progress(), product.households());
        }
    }
}
