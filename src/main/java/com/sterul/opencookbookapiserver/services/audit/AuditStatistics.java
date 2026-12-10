package com.sterul.opencookbookapiserver.services.audit;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.projections.KeyCount;
import com.sterul.opencookbookapiserver.services.insights.Count;
import com.sterul.opencookbookapiserver.services.insights.Recent;

/**
 * What the audit log says about the recent past. Facts of an action count only where it succeeded; refusals and
 * failures are counted as such.
 */
@Service
@Transactional(readOnly = true)
public class AuditStatistics {

    private final AuditLogRepository repository;
    private final Recent recent;
    private final Clock clock;

    public AuditStatistics(AuditLogRepository repository, Recent recent, Clock clock) {
        this.repository = repository;
        this.recent = recent;
        this.clock = clock;
    }

    /** @param changesPerDay keyed yyyy-mm-dd; a day without changes is left out */
    public record Overview(long peopleToday, long peopleLast7Days, long peopleLast30Days,
            Map<AuditOutcome, Long> changesByOutcome, List<Count> changesPerDay, List<Count> byCredential,
            List<Count> actions, List<Count> reasons, List<Count> failingActions) {
    }

    public Overview overview() {
        var since = recent.start();
        return new Overview(
                repository.countPeople(LocalDate.now(clock).atStartOfDay(clock.getZone()).toInstant()),
                repository.countPeople(clock.instant().minus(Duration.ofDays(7))),
                repository.countPeople(since),
                everyOutcome(repository.countByOutcome(since)),
                Count.of(repository.countByDay(clock.getZone().getId(), since)),
                Count.of(repository.countByCredential(since)),
                Count.of(repository.countByAction(since, Recent.RANKED)),
                Count.of(repository.countByReason(since, Recent.RANKED)),
                Count.of(repository.countByAction(AuditOutcome.FAILED.name(), since, Recent.RANKED)));
    }

    /** How often the actions succeeded recently. */
    public long succeeded(Set<AuditAction> actions) {
        return repository.countSucceeded(names(actions), recent.start());
    }

    /** How often the actions succeeded recently with the detail at the value. */
    public long succeededWith(Set<AuditAction> actions, AuditDetail detail, Object value) {
        return repository.countSucceededWith(names(actions), detail.name(), String.valueOf(value), recent.start());
    }

    /** How the actions ended recently; every outcome is listed, so none reads as unknown. */
    public Map<AuditOutcome, Long> byOutcome(Set<AuditAction> actions) {
        return everyOutcome(repository.countByOutcome(names(actions), recent.start()));
    }

    /** How many people took the actions recently. */
    public long people(Set<AuditAction> actions) {
        return repository.countPeople(names(actions), recent.start());
    }

    /** How many entities the actions were taken on recently. */
    public long targets(Set<AuditAction> actions) {
        return repository.countTargets(names(actions), recent.start());
    }

    /** A count detail summed over the actions' recent successes. */
    public long sum(Set<AuditAction> actions, AuditDetail detail) {
        return repository.sumDetail(names(actions), detail.name(), recent.start());
    }

    /** How often each value of a detail was recorded recently with one of the outcomes, most frequent first. */
    public List<Count> ranking(Set<AuditAction> actions, AuditDetail detail, Set<AuditOutcome> outcomes) {
        return Count.of(repository.countByDetail(names(actions), names(outcomes), detail.name(), recent.start(),
                Recent.RANKED));
    }

    /** Why the actions were refused or failed recently, most frequent first. */
    public List<Count> reasons(Set<AuditAction> actions) {
        return Count.of(repository.countByReason(names(actions), recent.start(), Recent.RANKED));
    }

    /** By target id: how many people acted on each recently. */
    public Map<String, Long> peopleByTarget(Set<AuditAction> actions) {
        return repository.countPeopleByTarget(names(actions), recent.start()).stream()
                .collect(Collectors.toMap(KeyCount::getKey, KeyCount::getCount));
    }

    private static Map<AuditOutcome, Long> everyOutcome(List<KeyCount> counts) {
        var outcomes = new EnumMap<AuditOutcome, Long>(AuditOutcome.class);
        EnumSet.allOf(AuditOutcome.class).forEach(outcome -> outcomes.put(outcome, 0L));
        counts.forEach(count -> outcomes.put(AuditOutcome.valueOf(count.getKey()), count.getCount()));
        return outcomes;
    }

    private static List<String> names(Collection<? extends Enum<?>> constants) {
        return constants.stream().map(Enum::name).toList();
    }
}
