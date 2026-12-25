package com.sterul.opencookbookapiserver.configurations;

import org.springframework.boot.task.ThreadPoolTaskSchedulerCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.sterul.opencookbookapiserver.services.instance.Maintenance;

@Configuration
public class ScheduledJobsConfiguration {

    @Bean
    ThreadPoolTaskSchedulerCustomizer jobsWaitForMaintenance(Maintenance maintenance) {
        return scheduler -> scheduler.setTaskDecorator(job -> () -> runOutsideMaintenance(job, maintenance));
    }

    /** Late rather than not at all: a repeated job that skips one run is never scheduled again. */
    private static void runOutsideMaintenance(Runnable job, Maintenance maintenance) {
        try {
            maintenance.enter();
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return;
        }
        try {
            job.run();
        } finally {
            maintenance.leave();
        }
    }
}
