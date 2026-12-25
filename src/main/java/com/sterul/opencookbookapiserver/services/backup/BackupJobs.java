package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.FailureReason;

import lombok.extern.slf4j.Slf4j;

/** Runs backups and restores in the background, never two at once. */
@Component
@Slf4j
public class BackupJobs {

    public enum Kind {
        BACKUP, RESTORE
    }

    public record Running(Kind kind, Instant startedAt) {
    }

    public record Failure(Kind kind, Instant startedAt, String reason) {
    }

    interface Work {
        void run() throws IOException;
    }

    private final TaskExecutor taskExecutor;
    private final Clock clock;
    private final AtomicReference<Running> running = new AtomicReference<>();
    private final AtomicReference<Failure> lastFailure = new AtomicReference<>();

    public BackupJobs(@Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor, Clock clock) {
        this.taskExecutor = taskExecutor;
        this.clock = clock;
    }

    public Optional<Running> running() {
        return Optional.ofNullable(running.get());
    }

    /** Of the last job, if it failed. */
    public Optional<Failure> lastFailure() {
        return Optional.ofNullable(lastFailure.get());
    }

    void start(Kind kind, Work work) {
        if (!startIfFree(kind, work)) {
            throw ApiException.withReason(ApiErrorCode.CONFLICT, "Another backup or restore is still running", null);
        }
    }

    boolean startIfFree(Kind kind, Work work) {
        var job = new Running(kind, clock.instant());
        if (!running.compareAndSet(null, job)) {
            return false;
        }
        lastFailure.set(null);
        taskExecutor.execute(() -> run(job, work));
        return true;
    }

    private void run(Running job, Work work) {
        try {
            work.run();
        } catch (Throwable e) {
            log.error("The {} started at {} failed", job.kind(), job.startedAt(), e);
            lastFailure.set(new Failure(job.kind(), job.startedAt(),
                    e instanceof BackupException ? e.getMessage() : FailureReason.of(e)));
        } finally {
            running.set(null);
        }
    }
}
