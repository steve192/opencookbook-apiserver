package com.sterul.opencookbookapiserver.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.sterul.opencookbookapiserver.entities.seasonal.SeasonalProduce;

public interface SeasonalProduceRepository extends JpaRepository<SeasonalProduce, Long> {

    /**
     * The months are filled in batches ({@code default_batch_fetch_size}): fetch-joining them would multiply the rows
     * of the food's names.
     */
    @EntityGraph(attributePaths = {"food", "food.names"})
    List<SeasonalProduce> findDistinctByMonthsRegion(String region);
}
