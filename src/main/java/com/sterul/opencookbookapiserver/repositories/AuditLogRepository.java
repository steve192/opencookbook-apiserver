package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.repositories.projections.KeyCount;

/**
 * Aggregates take action names, so one query serves every feature. Facts of an action count only where it
 * succeeded; refusals and failures are counted as such.
 */
public interface AuditLogRepository extends JpaRepository<AuditLogEntry, Long>, JpaSpecificationExecutor<AuditLogEntry> {

    @Modifying
    @Query("delete from AuditLogEntry entry where entry.at < :before")
    int deleteOlderThan(@Param("before") Instant before);

    @Override
    @EntityGraph(attributePaths = {"user", "household"})
    Page<AuditLogEntry> findAll(Specification<AuditLogEntry> specification, Pageable pageable);

    @Query(value = "select count(*) from audit_log "
            + "where at >= :since and action in (:actions) and outcome = 'SUCCEEDED'", nativeQuery = true)
    long countSucceeded(@Param("actions") Collection<String> actions, @Param("since") Instant since);

    @Query(value = "select count(*) from audit_log where at >= :since and action in (:actions) "
            + "and outcome = 'SUCCEEDED' and details ->> :detail = :value", nativeQuery = true)
    long countSucceededWith(@Param("actions") Collection<String> actions, @Param("detail") String detail,
            @Param("value") String value, @Param("since") Instant since);

    @Query(value = "select count(distinct user_id) from audit_log "
            + "where at >= :since and action in (:actions) and outcome = 'SUCCEEDED'", nativeQuery = true)
    long countPeople(@Param("actions") Collection<String> actions, @Param("since") Instant since);

    @Query(value = "select count(distinct target_id) from audit_log "
            + "where at >= :since and action in (:actions) and outcome = 'SUCCEEDED'", nativeQuery = true)
    long countTargets(@Param("actions") Collection<String> actions, @Param("since") Instant since);

    @Query(value = "select coalesce(sum((details ->> :detail)::bigint), 0) from audit_log "
            + "where at >= :since and action in (:actions) and outcome = 'SUCCEEDED'", nativeQuery = true)
    long sumDetail(@Param("actions") Collection<String> actions, @Param("detail") String detail,
            @Param("since") Instant since);

    @Query(value = "select details ->> :detail as key, count(*) as count from audit_log "
            + "where at >= :since and action in (:actions) and outcome in (:outcomes) and jsonb_exists(details, :detail) "
            + "group by 1 order by 2 desc limit :limit", nativeQuery = true)
    List<KeyCount> countByDetail(@Param("actions") Collection<String> actions,
            @Param("outcomes") Collection<String> outcomes, @Param("detail") String detail,
            @Param("since") Instant since, @Param("limit") int limit);

    @Query(value = "select action as key, count(*) as count from audit_log "
            + "where at >= :since group by 1 order by 2 desc limit :limit", nativeQuery = true)
    List<KeyCount> countByAction(@Param("since") Instant since, @Param("limit") int limit);

    @Query(value = "select action as key, count(*) as count from audit_log "
            + "where at >= :since and outcome = :outcome group by 1 order by 2 desc limit :limit", nativeQuery = true)
    List<KeyCount> countByAction(@Param("outcome") String outcome, @Param("since") Instant since,
            @Param("limit") int limit);

    @Query(value = "select reason as key, count(*) as count from audit_log "
            + "where at >= :since and action in (:actions) and reason is not null group by 1 order by 2 desc limit :limit",
            nativeQuery = true)
    List<KeyCount> countByReason(@Param("actions") Collection<String> actions, @Param("since") Instant since,
            @Param("limit") int limit);

    @Query(value = "select reason as key, count(*) as count from audit_log "
            + "where at >= :since and reason is not null group by 1 order by 2 desc limit :limit", nativeQuery = true)
    List<KeyCount> countByReason(@Param("since") Instant since, @Param("limit") int limit);

    @Query(value = "select outcome as key, count(*) as count from audit_log where at >= :since group by 1",
            nativeQuery = true)
    List<KeyCount> countByOutcome(@Param("since") Instant since);

    @Query(value = "select outcome as key, count(*) as count from audit_log "
            + "where at >= :since and action in (:actions) group by 1", nativeQuery = true)
    List<KeyCount> countByOutcome(@Param("actions") Collection<String> actions, @Param("since") Instant since);

    @Query(value = "select credential as key, count(*) as count from audit_log where at >= :since group by 1",
            nativeQuery = true)
    List<KeyCount> countByCredential(@Param("since") Instant since);

    /** Per day in the time zone given, keyed yyyy-mm-dd, oldest first. */
    @Query(value = "select to_char(at at time zone :zone, 'YYYY-MM-DD') as key, count(*) as count from audit_log "
            + "where at >= :since group by 1 order by 1", nativeQuery = true)
    List<KeyCount> countByDay(@Param("zone") String zone, @Param("since") Instant since);

    @Query(value = "select count(distinct user_id) from audit_log where at >= :since", nativeQuery = true)
    long countPeople(@Param("since") Instant since);

    /** Per target, how many people acted on it. */
    @Query(value = "select target_id as key, count(distinct user_id) as count from audit_log "
            + "where at >= :since and action in (:actions) and outcome = 'SUCCEEDED' group by 1", nativeQuery = true)
    List<KeyCount> countPeopleByTarget(@Param("actions") Collection<String> actions, @Param("since") Instant since);

    /** Of the targets given, the value a detail had the last time it was recorded. */
    @Query(value = "select distinct on (target_id) target_id as key, details ->> :detail as value from audit_log "
            + "where target_type = :type and target_id = any(:ids) and action in (:actions) and outcome = 'SUCCEEDED' "
            + "and jsonb_exists(details, :detail) order by target_id, at desc", nativeQuery = true)
    List<LatestDetail> findLatestDetail(@Param("type") String type, @Param("ids") String[] ids,
            @Param("actions") Collection<String> actions, @Param("detail") String detail);

    interface LatestDetail {

        String getKey();

        String getValue();
    }
}
