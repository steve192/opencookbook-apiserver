package com.sterul.opencookbookapiserver.services;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.PlanScope;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.household.Household;
import com.sterul.opencookbookapiserver.repositories.HouseholdRepository;
import com.sterul.opencookbookapiserver.repositories.PlanDraftRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.repositories.WeekplanDayRepository;
import com.sterul.opencookbookapiserver.repositories.WeekplanDayRepository.PlanFigures;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;
import com.sterul.opencookbookapiserver.services.insights.Recent;
import com.sterul.opencookbookapiserver.services.shopping.ShoppingInsights;

/** How weekplans are used, for administrators: state from the plans, behavior from the audit log. */
@Service
public class WeekplanInsights {

    private final WeekplanDayRepository days;
    private final PlanDraftRepository drafts;
    private final UserRepository users;
    private final HouseholdRepository households;
    private final AuditStatistics auditLog;
    private final Recent recent;
    private final Clock clock;

    public WeekplanInsights(WeekplanDayRepository days, PlanDraftRepository drafts, UserRepository users,
            HouseholdRepository households, AuditStatistics auditLog, Recent recent, Clock clock) {
        this.days = days;
        this.drafts = drafts;
        this.users = users;
        this.households = households;
        this.auditLog = auditLog;
        this.recent = recent;
        this.clock = clock;
    }

    /** A plan is a person's or a household's, once it holds a meal; drafts are those generated recently. */
    public record PlanUse(PlanScope scope, long plannedDays, MealMix meals, LocalDate firstDate, LocalDate lastDate,
            Instant lastChange, long draftsGenerated, long draftsAccepted) {
    }

    /** Planned meals over all days, by kind. */
    public record MealMix(long recipe, long quick, long leftover) {
    }

    /**
     * Behavior is recent, state is now.
     *
     * @param medianDaysPlannedAhead over the plans with a meal from today on; null when there is none
     */
    public record Overview(long personalPlans, long householdPlans, long plannedDays, MealMix meals,
            Long medianDaysPlannedAhead, long peoplePlanning, long daySaves, long draftsGenerated,
            long draftsRerolled, long slotsRerolled, long draftsAccepted, long draftsDiscarded,
            long itemsListedForMeals) {
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        var plans = days.findPlanFigures();
        var today = LocalDate.now(clock);
        return new Overview(
                plans.stream().filter(plan -> plan.getHouseholdId() == null).count(),
                plans.stream().filter(plan -> plan.getHouseholdId() != null).count(),
                plans.stream().mapToLong(PlanFigures::getPlannedDays).sum(),
                new MealMix(plans.stream().mapToLong(PlanFigures::getRecipeMeals).sum(),
                        plans.stream().mapToLong(PlanFigures::getQuickMeals).sum(),
                        plans.stream().mapToLong(PlanFigures::getLeftoverMeals).sum()),
                medianDaysAhead(plans, today),
                auditLog.people(EnumSet.of(AuditAction.WEEKPLAN_DAY_SAVED)),
                succeeded(AuditAction.WEEKPLAN_DAY_SAVED),
                succeeded(AuditAction.PLAN_DRAFT_GENERATED),
                succeeded(AuditAction.PLAN_DRAFT_REROLLED),
                succeeded(AuditAction.PLAN_DRAFT_SLOT_REROLLED),
                succeeded(AuditAction.PLAN_DRAFT_ACCEPTED),
                succeeded(AuditAction.PLAN_DRAFT_DISCARDED),
                auditLog.sum(ShoppingInsights.ITEM_CHANGES, AuditDetail.ITEMS_ADDED_FOR_MEAL));
    }

    @Transactional(readOnly = true)
    public List<PlanUse> plans() {
        var plans = days.findPlanFigures();
        var draftsByPlan = drafts.findDraftFigures(recent.start()).stream()
                .collect(Collectors.toMap(draft -> new Planner(draft.getUserId(), draft.getHouseholdId()),
                        Function.identity()));
        var owners = byId(users.findAllById(plans.stream().map(PlanFigures::getUserId).filter(Objects::nonNull).toList()),
                CookpalUser::getUserId);
        var householdsById = byId(households.findAllById(
                plans.stream().map(PlanFigures::getHouseholdId).filter(Objects::nonNull).toList()), Household::getId);
        return plans.stream().map(plan -> {
            var draftsOfPlan = draftsByPlan.get(new Planner(plan.getUserId(), plan.getHouseholdId()));
            var scope = plan.getHouseholdId() == null ? PlanScope.of(owners.get(plan.getUserId()))
                    : PlanScope.of(householdsById.get(plan.getHouseholdId()));
            return new PlanUse(scope, plan.getPlannedDays(),
                    new MealMix(plan.getRecipeMeals(), plan.getQuickMeals(), plan.getLeftoverMeals()),
                    plan.getFirstDate(), plan.getLastDate(), plan.getLastChange(),
                    draftsOfPlan == null ? 0 : draftsOfPlan.getGenerated(),
                    draftsOfPlan == null ? 0 : draftsOfPlan.getAccepted());
        }).toList();
    }

    /** Exactly one of the two is set, as in the plan's rows. */
    private record Planner(Long userId, String householdId) {
    }

    private long succeeded(AuditAction action) {
        return auditLog.succeeded(Set.of(action));
    }

    private static Long medianDaysAhead(List<PlanFigures> plans, LocalDate today) {
        var ahead = plans.stream().map(PlanFigures::getLastDate).filter(last -> !last.isBefore(today))
                .map(last -> ChronoUnit.DAYS.between(today, last)).sorted().toList();
        if (ahead.isEmpty()) {
            return null;
        }
        // Interpolated like the shopping median (percentile_cont), rounded to whole days.
        var middle = ahead.size() / 2;
        return ahead.size() % 2 == 1 ? ahead.get(middle)
                : Math.round((ahead.get(middle - 1) + ahead.get(middle)) / 2.0);
    }

    private static <K, V> Map<K, V> byId(List<V> entities, Function<V, K> id) {
        return entities.stream().collect(Collectors.toMap(id, Function.identity()));
    }
}
