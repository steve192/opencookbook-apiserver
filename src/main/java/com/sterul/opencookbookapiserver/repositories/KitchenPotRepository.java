package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.diary.KitchenPot;
import com.sterul.opencookbookapiserver.entities.household.Household;

public interface KitchenPotRepository extends JpaRepository<KitchenPot, Long> {

    @Query("select pot from KitchenPot pot where pot.owner = :user or pot.household in :households order by lower(pot.name), pot.id")
    List<KitchenPot> findOf(CookpalUser user, Collection<Household> households);

    @Query("select pot from KitchenPot pot where pot.id = :id and (pot.owner = :user or pot.household in :households)")
    Optional<KitchenPot> findOneOf(Long id, CookpalUser user, Collection<Household> households);
}
