package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.shopping.ItemChange;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingList;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingListEvent;
import com.sterul.opencookbookapiserver.repositories.projections.NamedProduct;

public interface ShoppingListEventRepository extends JpaRepository<ShoppingListEvent, Long> {

    @EntityGraph(attributePaths = "actor")
    Slice<ShoppingListEvent> findAllByListOrderByAtDescIdDesc(ShoppingList list, Pageable pageable);

    List<ShoppingListEvent> findAllByListAndProductKeyAndKindOrderByAtDescIdDesc(ShoppingList list, String productKey,
            ItemChange kind, Limit limit);

    @Modifying
    @Query("delete from ShoppingListEvent event where event.list = :list and event.nameKey = :nameKey "
            + "and event.kind = :kind and event.at = :at")
    void deleteEvent(@Param("list") ShoppingList list, @Param("nameKey") String nameKey,
            @Param("kind") ItemChange kind, @Param("at") Instant at);

    @Modifying
    @Query("delete from ShoppingListEvent event where event.list = :list and event.itemId = :itemId "
            + "and event.at >= :since")
    void deleteSince(@Param("list") ShoppingList list, @Param("itemId") String itemId, @Param("since") Instant since);

    /** Each name's latest event of that kind since then, newest first. */
    @Query("select event from ShoppingListEvent event where event.list = :list and event.kind = :kind "
            + "and event.at >= :since and event.at = (select max(other.at) from ShoppingListEvent other "
            + "where other.list = event.list and other.nameKey = event.nameKey and other.kind = :kind) "
            + "order by event.at desc")
    List<ShoppingListEvent> findLatestPerNameSince(@Param("list") ShoppingList list, @Param("kind") ItemChange kind,
            @Param("since") Instant since, Limit limit);

    @Query("select distinct new com.sterul.opencookbookapiserver.repositories.projections.NamedProduct("
            + "event.list.id, event.nameKey, event.productKey) from ShoppingListEvent event")
    List<NamedProduct> findNamedProducts();

    /** What is on the list now, by the product its name counts as; an item without a trace in the history is left out. */
    @Query("select distinct new com.sterul.opencookbookapiserver.repositories.projections.NamedProduct("
            + "event.list.id, event.nameKey, event.productKey) from ShoppingListEvent event join ShoppingItem item "
            + "on item.list = event.list and item.nameKey = event.nameKey "
            + "where event.list = :list and item.status = ItemStatus.ACTIVE and item.deleted = false")
    List<NamedProduct> findProductsOn(@Param("list") ShoppingList list);

    @Modifying
    @Query("update ShoppingListEvent event set event.productKey = :productKey "
            + "where event.list = :list and event.nameKey = :nameKey")
    void countAs(@Param("list") ShoppingList list, @Param("nameKey") String nameKey,
            @Param("productKey") String productKey);

    @Modifying
    @Query("delete from ShoppingListEvent event where event.at < :before")
    int deleteBefore(@Param("before") Instant before);
}
