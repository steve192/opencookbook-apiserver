package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.diary.UnbrandedFood;

public interface UnbrandedFoodRepository extends JpaRepository<UnbrandedFood, Long> {

    @Query("select unbranded.id from UnbrandedFood unbranded where unbranded.id in :foodIds")
    Set<Long> findIdsAmong(Collection<Long> foodIds);
}
