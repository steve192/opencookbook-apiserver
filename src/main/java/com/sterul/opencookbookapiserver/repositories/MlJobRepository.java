package com.sterul.opencookbookapiserver.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;

public interface MlJobRepository extends JpaRepository<MlJob, String> {

    Optional<MlJob> findByIdAndOwner(String id, CookpalUser owner);

    List<MlJob> findByStatusIn(List<MlJobStatus> statuses);

    // These three ask the same question of different scopes, so they spell the predicate the
    // same way. Written out rather than derived from the method name: the derived spelling of
    // "counts towards quota and created no earlier than" is longer than the query itself.

    /** How many of somebody's scans of these types since the given moment still count against their day. */
    @Query("select count(job) from MlJob job where job.owner = :owner and job.jobType in :jobTypes "
            + "and job.createdOn >= :since and job.countsTowardsQuota = true")
    long countUsageSince(@Param("owner") CookpalUser owner, @Param("jobTypes") Set<String> jobTypes,
            @Param("since") Instant since);

    /** Those scans of every type, for when they are to be stopped counting. */
    @Query("select job from MlJob job where job.owner = :owner "
            + "and job.createdOn >= :since and job.countsTowardsQuota = true")
    List<MlJob> findUsageSince(@Param("owner") CookpalUser owner, @Param("since") Instant since);

    /** Everyone who has run a scan since the given moment, and how many of each type they ran. */
    @Query("select job.owner as owner, job.jobType as jobType, count(job) as used from MlJob job "
            + "where job.createdOn >= :since and job.countsTowardsQuota = true "
            + "group by job.owner, job.jobType")
    List<QuotaUsage> findUsagePerUserSince(@Param("since") Instant since);

    interface QuotaUsage {
        CookpalUser getOwner();

        String getJobType();

        long getUsed();
    }

    int deleteByFinishedAtBefore(Instant cutoff);

    /** How many jobs are in each state, in one pass rather than a count per state. */
    @Query("select job.status as status, count(job) as count from MlJob job group by job.status")
    List<StatusCount> countGroupedByStatus();

    @Query("select job.status as status, count(job) as count from MlJob job "
            + "where job.jobType = :jobType and job.createdOn >= :since group by job.status")
    List<StatusCount> countGroupedByStatusSince(@Param("jobType") String jobType, @Param("since") Instant since);

    interface StatusCount {
        MlJobStatus getStatus();

        long getCount();
    }

    List<MlJob> findTop50ByStatusOrderByCreatedOnDesc(MlJobStatus status);

    /** Newest first. A null owner or state means "any". */
    @Query("select job from MlJob job where (:userId is null or job.owner.userId = :userId) "
            + "and (:status is null or job.status = :status) order by job.createdOn desc")
    List<MlJob> findMatching(@Param("userId") Long userId, @Param("status") MlJobStatus status);
}
