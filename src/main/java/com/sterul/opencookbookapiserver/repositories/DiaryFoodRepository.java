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
import com.sterul.opencookbookapiserver.entities.diary.DiaryFood;

public interface DiaryFoodRepository extends JpaRepository<DiaryFood, Long> {

    List<DiaryFood> findAllByGtin(String gtin);

    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    List<DiaryFood> findAllByOwnerOrderByName(CookpalUser owner);

    Optional<DiaryFood> findByIdAndOwner(Long id, CookpalUser owner);

    Optional<DiaryFood> findByGtinAndOwner(String gtin, CookpalUser owner);

    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    List<DiaryFood> findAllByGtinIsNotNullOrderByName();

    /** What somebody can use whose name holds the text: their own first, then their fellows', then everybody's. */
    @EntityGraph(attributePaths = {"catalogueFood.variantOf"})
    @Query("select food from DiaryFood food where (food.owner is null or food.owner = :user or food.owner.userId in :fellowIds) "
            + "and lower(food.name) like concat('%', lower(:text), '%') escape '!' "
            + "order by case when food.owner = :user then 0 when food.owner is not null then 1 else 2 end, food.lastChange desc")
    List<DiaryFood> findUsableNamed(String text, CookpalUser user, Collection<Long> fellowIds, Limit limit);

    boolean existsByCatalogueFood(CatalogueFood food);

    /** Until the transaction ends nobody else decides about sharing this barcode. */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtext('diary_food ' || :gtin))) locked", nativeQuery = true)
    int lockBarcode(String gtin);

    @Modifying
    @Query("update DiaryFood food set food.catalogueFood = :target where food.catalogueFood = :source")
    void moveToCatalogueFood(CatalogueFood source, CatalogueFood target);
}
