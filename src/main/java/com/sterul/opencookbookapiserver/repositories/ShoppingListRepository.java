package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.shopping.ShoppingList;

import jakarta.persistence.LockModeType;

public interface ShoppingListRepository extends ScopedRepository<ShoppingList> {

    default List<ShoppingList> findAllIn(PlanScope scope) {
        return findAllByOwnerAndHouseholdOrderByDefaultListDescNameAsc(scope.owner(), scope.household());
    }

    /** Serialises writers of one list, so versions never repeat. */
    default Optional<ShoppingList> lockIn(Long id, PlanScope scope) {
        return findLockedByIdAndOwnerAndHousehold(id, scope.owner(), scope.household());
    }

    default Optional<ShoppingList> findDefaultIn(PlanScope scope) {
        return findByOwnerAndHouseholdAndDefaultListTrue(scope.owner(), scope.household());
    }

    default long countIn(PlanScope scope) {
        return countByOwnerAndHousehold(scope.owner(), scope.household());
    }

    List<ShoppingList> findAllByOwnerAndHouseholdOrderByDefaultListDescNameAsc(CookpalUser owner, Household household);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShoppingList> findLockedById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ShoppingList> findLockedByIdAndOwnerAndHousehold(Long id, CookpalUser owner, Household household);

    Optional<ShoppingList> findByOwnerAndHouseholdAndDefaultListTrue(CookpalUser owner, Household household);

    long countByOwnerAndHousehold(CookpalUser owner, Household household);

    @Query("select list.id from ShoppingList list where list.household is not null")
    List<Long> findHouseholdListIds();

    @Query("select list from ShoppingList list left join fetch list.owner left join fetch list.household")
    List<ShoppingList> findAllWithScope();

    /** Owners of personal lists and members of households with a list. */
    @Query(value = "select count(*) from (select owner_user_id from shopping_list where owner_user_id is not null "
            + "union select membership.member_user_id from household_membership membership "
            + "join shopping_list list on list.household_id = membership.household_id) people", nativeQuery = true)
    long countPeopleWithAList();

    @Query(value = "select list.id as id, "
            + "(select count(*) from shopping_item item where item.list_id = list.id and item.status = 'ACTIVE' "
            + "and not item.deleted) as itemsOnList, "
            + "(select count(*) from shopping_list_event event where event.list_id = list.id "
            + "and event.kind = 'BOUGHT' and event.at >= :since) as boughtSince, "
            + "(select count(*) from shopping_regular regular where regular.list_id = list.id "
            + "and regular.rhythm_seconds is not null) as regularItems "
            + "from shopping_list list", nativeQuery = true)
    List<ListFigures> findFigures(@Param("since") Instant since);

    interface ListFigures {

        Long getId();

        long getItemsOnList();

        long getBoughtSince();

        long getRegularItems();
    }
}
