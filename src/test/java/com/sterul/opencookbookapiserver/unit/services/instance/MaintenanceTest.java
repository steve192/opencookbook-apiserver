package com.sterul.opencookbookapiserver.unit.services.instance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.services.instance.Maintenance;

class MaintenanceTest {

    private final Maintenance maintenance = new Maintenance();

    @Test
    void nobodyEntersUntilItIsOpenedAgain() throws Exception {
        assertTrue(maintenance.close(Duration.ofSeconds(1)));
        assertFalse(maintenance.tryEnter());

        maintenance.open();
        assertTrue(maintenance.tryEnter());
    }

    @Test
    void itWaitsForWhoeverIsStillInside() throws Exception {
        assertTrue(maintenance.tryEnter());
        var closing = CompletableFuture.supplyAsync(() -> {
            try {
                return maintenance.close(Duration.ofSeconds(10));
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        });
        // Refused as soon as closing has begun, although somebody is still inside.
        while (maintenance.tryEnter()) {
            maintenance.leave();
        }
        assertFalse(closing.isDone());

        maintenance.leave();
        assertTrue(closing.get(10, TimeUnit.SECONDS));
    }

    @Test
    void itOpensAgainWhenSomebodyStaysTooLong() throws Exception {
        assertTrue(maintenance.tryEnter());

        assertFalse(maintenance.close(Duration.ofMillis(10)));
        assertTrue(maintenance.tryEnter());
    }
}
