package com.sterul.opencookbookapiserver.services.insights;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

/** What the admin statistics call recent, and how long their rankings are. */
@Component
public class Recent {

    public static final Duration PERIOD = Duration.ofDays(30);

    public static final int RANKED = 10;

    private final Clock clock;

    public Recent(Clock clock) {
        this.clock = clock;
    }

    public Instant start() {
        return clock.instant().minus(PERIOD);
    }
}
