package com.sterul.opencookbookapiserver.services.shopping.history;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.sterul.opencookbookapiserver.repositories.ShoppingListRepository;
import com.sterul.opencookbookapiserver.repositories.projections.NamedProduct;

import lombok.extern.slf4j.Slf4j;

/** Keeps the lists' histories in step with the catalogue, which may tell a name's product only later, or another one. */
@Service
@Slf4j
public class ProductRegrouping {

    private final ShoppingListRepository lists;
    private final ShoppingHistory history;
    private final ShoppingRegulars regulars;
    private final ProductKeys products;
    private final TransactionTemplate perList;

    public ProductRegrouping(ShoppingListRepository lists, ShoppingHistory history, ShoppingRegulars regulars,
            ProductKeys products, PlatformTransactionManager transactionManager) {
        this.lists = lists;
        this.history = history;
        this.regulars = regulars;
        this.products = products;
        this.perList = new TransactionTemplate(transactionManager);
    }

    public void regroup() {
        if (!products.areReady()) {
            return;
        }
        var named = Stream.concat(history.namedProducts().stream(), regulars.mutedProducts().stream())
                .distinct().toList();
        // Looked up before any list is locked, as each name takes a search through the catalogue.
        var current = named.stream().map(NamedProduct::nameKey).distinct()
                .collect(Collectors.toMap(Function.identity(), products::of));
        var recountedByList = named.stream()
                .filter(name -> !current.get(name.nameKey()).equals(name.productKey()))
                .collect(Collectors.groupingBy(NamedProduct::listId, Collectors.mapping(
                        name -> new RecountedName(name.nameKey(), name.productKey(), current.get(name.nameKey())),
                        Collectors.toList())));
        recountedByList.forEach(this::recount);
    }

    private void recount(Long listId, List<RecountedName> names) {
        try {
            perList.executeWithoutResult(status -> lists.findLockedById(listId).ifPresent(list -> {
                history.recount(list, names);
                regulars.recount(list, names);
            }));
            log.info("Regrouped {} item names on shopping list {}", names.size(), listId);
        } catch (RuntimeException e) {
            log.error("Regrouping the item names on shopping list {} failed", listId, e);
        }
    }
}
