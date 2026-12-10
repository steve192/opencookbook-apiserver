package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.entities.planning.PlanDraft;
import com.sterul.opencookbookapiserver.entities.planning.PlanningProfile;
import com.sterul.opencookbookapiserver.entities.PlanScope;

public interface PlanDraftRepository extends ScopedRepository<PlanDraft> {

    /** A list, because drafts made before one-open-draft-per-week may overlap. */
    default List<PlanDraft> findOpenFor(LocalDate startDate, PlanScope scope) {
        return findAllByOwnerAndHouseholdAndStartDateAndStatus(scope.owner(), scope.household(), startDate,
                PlanDraft.Status.DRAFT);
    }

    default List<PlanDraft> findOpenIn(PlanScope scope) {
        return findAllByOwnerAndHouseholdAndStatus(scope.owner(), scope.household(), PlanDraft.Status.DRAFT);
    }

    List<PlanDraft> findAllByOwnerAndHouseholdAndStartDateAndStatus(CookpalUser owner, Household household,
            LocalDate startDate, PlanDraft.Status status);

    List<PlanDraft> findAllByOwnerAndHouseholdAndStatus(CookpalUser owner, Household household,
            PlanDraft.Status status);

    List<PlanDraft> findAllByProfileAndStatus(PlanningProfile profile, PlanDraft.Status status);

    /** Per plan: drafts generated since then, and how many of them were accepted. */
    @Query(value = "select owner_user_id as userId, household_id as householdId, count(*) as generated, "
            + "count(*) filter (where status = 'ACCEPTED') as accepted from plan_draft where created_on >= :since "
            + "group by owner_user_id, household_id", nativeQuery = true)
    List<DraftFigures> findDraftFigures(@Param("since") Instant since);

    interface DraftFigures {

        Long getUserId();

        String getHouseholdId();

        long getGenerated();

        long getAccepted();
    }
}
