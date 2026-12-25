package com.sterul.opencookbookapiserver.services.instance;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

/** Keeps requests and scheduled jobs out while something replaces the data underneath them. */
@Component
public class Maintenance {

    private static final int ALL = Integer.MAX_VALUE;

    /** Every request and job holds one permit; maintenance holds them all. */
    private final Semaphore permits = new Semaphore(ALL);
    private volatile boolean closed;

    /** @return false during maintenance; true has to be followed by {@link #leave} */
    public boolean tryEnter() {
        return !closed && permits.tryAcquire();
    }

    /** Waits until maintenance is over; has to be followed by {@link #leave}. */
    public void enter() throws InterruptedException {
        permits.acquire();
    }

    public void leave() {
        permits.release();
    }

    /**
     * Refuses new requests and waits for whoever is still inside.
     *
     * @return false when they took longer than the patience, and the instance is open again
     */
    public boolean close(Duration patience) throws InterruptedException {
        closed = true;
        var alone = false;
        try {
            alone = permits.tryAcquire(ALL, patience.toMillis(), TimeUnit.MILLISECONDS);
        } finally {
            closed = alone;
        }
        return alone;
    }

    public void open() {
        permits.release(ALL);
        closed = false;
    }
}
