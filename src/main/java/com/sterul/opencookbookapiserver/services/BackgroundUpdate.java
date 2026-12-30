package com.sterul.opencookbookapiserver.services;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/** How far this server is with updating data it gets from elsewhere, for administrators to follow. */
public class BackgroundUpdate {

    public enum Step {
        CHECKING, DOWNLOADING, STORING
    }

    /**
     * @param file  the one being downloaded, else null
     * @param done  bytes of a download, else entries
     * @param total null when unknown
     */
    public record Progress(Step step, String file, long done, Long total) {
    }

    /** @param failure null when everything is up to date */
    public record Check(Instant at, String failure) {
    }

    /**
     * @param running   null while nothing happens
     * @param lastCheck null until the first one since the start is through
     */
    public record Status(Progress running, Check lastCheck) {
    }

    private static final Progress CHECKING = new Progress(Step.CHECKING, null, 0, null);

    private final Clock clock;
    private final AtomicReference<Progress> running = new AtomicReference<>();
    private final AtomicReference<Check> lastCheck = new AtomicReference<>();

    public BackgroundUpdate(Clock clock) {
        this.clock = clock;
    }

    public Status status() {
        return new Status(running.get(), lastCheck.get());
    }

    /** @return false when it is running already */
    public boolean begin() {
        return running.compareAndSet(null, CHECKING);
    }

    public void end() {
        running.set(null);
    }

    public VerifiedDownloads.Listener downloading(String file) {
        return (done, total) -> running.set(new Progress(Step.DOWNLOADING, file, done, total));
    }

    public void storing(long done, long total) {
        running.set(new Progress(Step.STORING, null, done, total));
    }

    public void succeeded() {
        lastCheck.set(new Check(clock.instant(), null));
    }

    public void failed(Exception failure) {
        lastCheck.set(new Check(clock.instant(), FailureReason.of(failure)));
    }
}
