package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryEntry;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.entities.diary.DiaryUnit;
import com.sterul.opencookbookapiserver.repositories.projections.EatenAmount;

public interface DiaryEntryRepository extends JpaRepository<DiaryEntry, String> {

    /** In the order they were added, with what their pictures need. */
    @Query("select entry from DiaryEntry entry left join fetch entry.catalogueFood food left join fetch food.variantOf "
            + "left join fetch entry.product product left join fetch product.catalogueFood linked "
            + "left join fetch linked.variantOf left join fetch entry.dish "
            + "where entry.userId = :userId and entry.eatenOn between :from and :to order by entry.eatenOn, entry.createdOn")
    List<DiaryEntry> findBetween(Long userId, LocalDate from, LocalDate to);

    @Query("select entry from DiaryEntry entry where entry.userId = :userId and entry.recipe.id = :recipeId "
            + "and entry.unit = :unit order by entry.eatenOn desc, entry.createdOn desc limit 1")
    Optional<DiaryEntry> findLastOfRecipe(Long userId, Long recipeId, DiaryUnit unit);

    /** What somebody had of any of these, the latest first. */
    @Query("select new com.sterul.opencookbookapiserver.repositories.projections.EatenAmount(entry.catalogueFood.id, product.id, product.gtin, "
            + "entry.openFoodFactsBarcode, entry.amount, entry.unit, entry.countedAs) "
            + "from DiaryEntry entry left join entry.product product where entry.userId = :userId "
            + "and entry.eatenOn >= :since and (entry.catalogueFood.id in :foodIds or product.id in :productIds or product.gtin in :gtins "
            + "or entry.openFoodFactsBarcode in :openFoodFactsBarcodes) order by entry.eatenOn desc, entry.createdOn desc")
    List<EatenAmount> findEaten(Long userId, LocalDate since, Collection<Long> foodIds, Collection<Long> productIds, Collection<String> gtins,
            Collection<String> openFoodFactsBarcodes);

    List<DiaryEntry> findAllByUserIdOrderByEatenOnAscCreatedOnAsc(Long userId);

    @Modifying
    @Query("delete from DiaryEntry entry where entry.userId = :userId")
    void deleteAllOf(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("update DiaryEntry entry set entry.product = :target where entry.product in :sources")
    void moveToProduct(Collection<DiaryProduct> sources, DiaryProduct target);

    @Modifying
    @Query("update DiaryEntry entry set entry.catalogueFood = :target where entry.catalogueFood = :source")
    void moveToCatalogueFood(CatalogueFood source, CatalogueFood target);
}
