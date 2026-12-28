package com.sterul.opencookbookapiserver.services.shopping.history;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.entities.shopping.ItemChange;
import com.sterul.opencookbookapiserver.services.shopping.sync.ShoppingItemChanged;
import com.sterul.opencookbookapiserver.services.shopping.sync.ShoppingItemSlipped;
import com.sterul.opencookbookapiserver.services.shopping.sync.ShoppingPurchaseTakenBack;

/** Records what people change on items in the same transaction, and has the regular items learn from it. */
@Component
class ShoppingHistoryListener {

    private final ShoppingHistory history;
    private final ShoppingRegulars regulars;
    private final ProductKeys products;

    ShoppingHistoryListener(ShoppingHistory history, ShoppingRegulars regulars, ProductKeys products) {
        this.history = history;
        this.regulars = regulars;
        this.products = products;
    }

    @EventListener
    void on(ShoppingItemChanged changed) {
        var product = products.of(changed.item().getNameKey());
        history.remember(changed, product);
        if (changed.kind() == ItemChange.BOUGHT) {
            regulars.learn(changed.list(), product);
        }
    }

    @EventListener
    void on(ShoppingItemSlipped slipped) {
        history.forgetSince(slipped.list(), slipped.itemId(), slipped.listedAt());
    }

    @EventListener
    void on(ShoppingPurchaseTakenBack takenBack) {
        history.takeBack(takenBack.list(), takenBack.nameKey(), takenBack.boughtAt());
        regulars.learn(takenBack.list(), products.of(takenBack.nameKey()));
    }
}
