package com.sterul.opencookbookapiserver.cronjobs;

import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsUpdater;

/** Looks for newer data of Open Food Facts on start and every hour. */
@EnableScheduling
@Configuration
public class OpenFoodFactsUpdateJob {

    private final OpenFoodFactsUpdater updater;
    private final TaskExecutor taskExecutor;

    public OpenFoodFactsUpdateJob(OpenFoodFactsUpdater updater, @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.updater = updater;
        this.taskExecutor = taskExecutor;
    }

    /** Not in the job itself: loading takes minutes, which would hold up the other jobs and restoring a backup. */
    @Scheduled(initialDelay = 0, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void update() {
        taskExecutor.execute(updater::update);
    }
}
