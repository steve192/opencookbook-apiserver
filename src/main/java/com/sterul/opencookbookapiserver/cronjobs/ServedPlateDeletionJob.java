package com.sterul.opencookbookapiserver.cronjobs;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.services.diary.DishService;

import lombok.extern.slf4j.Slf4j;

/** Forgets the plates somebody filled for others who never added them. */
@EnableScheduling
@Configuration
@Slf4j
public class ServedPlateDeletionJob {

    private static final int DAYS_KEPT = 2;

    private final DishService dishes;
    private final Clock clock;

    public ServedPlateDeletionJob(DishService dishes, Clock clock) {
        this.dishes = dishes;
        this.clock = clock;
    }

    @Scheduled(cron = "0 20 3 * * *")
    public void deleteOldPlates() {
        var deleted = dishes.forgetPlatesBefore(LocalDate.now(clock).minusDays(DAYS_KEPT));
        log.info("Deleted {} plates nobody added", deleted);
    }
}
