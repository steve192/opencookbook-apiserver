package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.CookedDish;
import com.sterul.opencookbookapiserver.entities.diary.ServedPlate;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;

public interface ServedPlateRepository extends JpaRepository<ServedPlate, Long> {

    @Query("select plate from ServedPlate plate join fetch plate.part part join fetch part.dish dish "
            + "join fetch plate.servedBy where plate.member = :member and plate.servedOn = :day order by part.id")
    List<ServedPlate> findServedTo(CookpalUser member, LocalDate day);

    @Modifying
    @Query("delete from ServedPlate plate where plate.member = :member and plate.servedOn = :day "
            + "and plate.part.id in (select part.id from CookedDishPart part where part.dish.recipe = :recipe)")
    void deleteServedTo(CookpalUser member, LocalDate day, Recipe recipe);

    @Modifying(flushAutomatically = true)
    @Query("delete from ServedPlate plate where plate.member = :member and plate.servedOn = :day "
            + "and plate.part.id in (select part.id from CookedDishPart part where part.dish = :dish)")
    void deleteServedFrom(CookedDish dish, CookpalUser member, LocalDate day);

    @Modifying
    @Query("delete from ServedPlate plate where plate.servedOn < :day")
    int deleteServedBefore(LocalDate day);
}
