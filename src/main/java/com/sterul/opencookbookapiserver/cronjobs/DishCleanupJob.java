package com.sterul.opencookbookapiserver.cronjobs;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.services.diary.CookingService;
import com.sterul.opencookbookapiserver.services.diary.DishService;

import lombok.extern.slf4j.Slf4j;

/** Forgets the plates somebody filled for others who never added them, and dishes nobody finished. */
@EnableScheduling
@Configuration
@Slf4j
public class DishCleanupJob {

    private static final int DAYS_PLATES_ARE_KEPT = 2;
    private static final Duration UNFINISHED_ARE_KEPT = Duration.ofDays(7);

    private final DishService dishes;
    private final CookingService cooking;
    private final Clock clock;

    public DishCleanupJob(DishService dishes, CookingService cooking, Clock clock) {
        this.dishes = dishes;
        this.cooking = cooking;
        this.clock = clock;
    }

    @Scheduled(cron = "0 20 3 * * *")
    public void forgetOldOnes() {
        var today = LocalDate.now(clock);
        var plates = dishes.forgetPlatesBefore(today.minusDays(DAYS_PLATES_ARE_KEPT));
        var unfinished = cooking.forgetUnfinished(clock.instant().minus(UNFINISHED_ARE_KEPT));
        log.info("Deleted {} plates nobody added and {} dishes nobody finished", plates, unfinished);
    }
}
