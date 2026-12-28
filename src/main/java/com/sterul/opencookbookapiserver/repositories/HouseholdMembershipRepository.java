package com.sterul.opencookbookapiserver.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.HouseholdMembership;
import com.sterul.opencookbookapiserver.repositories.projections.SharedCookbook;

public interface HouseholdMembershipRepository extends JpaRepository<HouseholdMembership, Long> {

    @Query("select membership from HouseholdMembership membership join fetch membership.household "
            + "where membership.member = :member order by membership.household.name")
    List<HouseholdMembership> findAllOfMember(@Param("member") CookpalUser member);

    @Query("select membership from HouseholdMembership membership join fetch membership.member "
            + "where membership.household.id = :householdId order by membership.id")
    List<HouseholdMembership> findAllInHousehold(@Param("householdId") String householdId);

    Optional<HouseholdMembership> findByHouseholdIdAndMember(String householdId, CookpalUser member);

    Optional<HouseholdMembership> findByHouseholdIdAndMemberUserId(String householdId, Long memberUserId);

    long countByHouseholdId(String householdId);

    long countByMember(CookpalUser member);

    long countByMemberAndShareRecipesTrue(CookpalUser member);

    @Query("select membership.member.userId from HouseholdMembership membership "
            + "where membership.household.id = :householdId")
    Set<Long> findMemberIds(@Param("householdId") String householdId);

    /** Every cookbook shown in a household the viewer is in, the viewer's own included. */
    @Query("select new com.sterul.opencookbookapiserver.repositories.projections.SharedCookbook("
            + "sharing.household.id, sharing.member.userId) from HouseholdMembership sharing "
            + "where sharing.shareRecipes and sharing.household in "
            + "(select mine.household from HouseholdMembership mine where mine.member = :viewer)")
    List<SharedCookbook> findCookbooksShownTo(@Param("viewer") CookpalUser viewer);

    /** Everybody sharing a household with them, themselves included if they are in one. */
    @Query("select fellow.member.userId from HouseholdMembership fellow where fellow.household in "
            + "(select mine.household from HouseholdMembership mine where mine.member = :member)")
    Set<Long> findFellowMemberIds(@Param("member") CookpalUser member);

    List<HouseholdMembership> findAllByMemberUserIdIn(Collection<Long> memberUserIds);

    /** The reader included, where the reader shares too. */
    @Query("select sharing.member.userId from HouseholdMembership sharing where sharing.shareCooking "
            + "and sharing.household in (select mine.household from HouseholdMembership mine "
            + "where mine.member = :reader and mine.shareCooking)")
    Set<Long> findMembersSharingCookingWith(@Param("reader") CookpalUser reader);

    @Query("select membership.member.userId from HouseholdMembership membership "
            + "where membership.household.id = :householdId and membership.shareRecipes")
    Set<Long> findSharingMemberIds(@Param("householdId") String householdId);
}
