package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;

public interface DiaryProductRepository extends JpaRepository<DiaryProduct, Long> {

    List<DiaryProduct> findAllByGtin(String gtin);

    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    List<DiaryProduct> findAllByOwnerOrderByName(CookpalUser owner);

    Optional<DiaryProduct> findByGtinAndOwner(String gtin, CookpalUser owner);

    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    List<DiaryProduct> findAllByGtinIsNotNullOrderByName();

    /** What somebody can use whose name holds the text: their own first, then their fellows', then everybody's. */
    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    @Query("select product from DiaryProduct product where (product.owner is null or product.owner = :user or product.owner.userId in :fellowIds) "
            + "and lower(concat(coalesce(product.brand, ''), ' ', product.name)) like concat('%', lower(:text), '%') escape '!' "
            + "order by case when product.owner = :user then 0 when product.owner is not null then 1 else 2 end, product.lastChange desc")
    List<DiaryProduct> findUsableNamed(String text, CookpalUser user, Collection<Long> fellowIds, Limit limit);

    /** With a brand that holds the text, whoever entered it. */
    @Query("select product from DiaryProduct product where lower(product.brand) like concat('%', lower(:text), '%') escape '!'")
    List<DiaryProduct> findAllOfBrandsNamed(String text);

    boolean existsByCatalogueFood(CatalogueFood food);

    /** Until the transaction ends nobody else decides about sharing this barcode. */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtext('diary_food ' || :gtin))) locked", nativeQuery = true)
    int lockBarcode(String gtin);

    @Query("select product.gtin from DiaryProduct product where product.id = :id")
    Optional<String> findGtin(Long id);

    /** To change it: read only once nobody else can change what is known for its barcode. */
    default Optional<DiaryProduct> findLocked(Long id) {
        findGtin(id).ifPresent(this::lockBarcode);
        return findById(id);
    }

    @Query("select product.gtin from DiaryProduct product where product.gtin is not null and product.owner is not null "
            + "group by product.gtin having count(product) >= :people order by product.gtin")
    List<String> findGtinsEnteredBy(int people);

    @Modifying
    @Query("update DiaryProduct product set product.catalogueFood = :target where product.catalogueFood = :source")
    void moveToCatalogueFood(CatalogueFood source, CatalogueFood target);
}
