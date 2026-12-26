package com.sterul.opencookbookapiserver.cronjobs;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.services.ml.DonatedScansService;

/** Tells the machine learning subsystem about deleted accounts. */
@EnableScheduling
@Configuration
@ConditionalOnMlConfigured
public class MlErasedAccountJob {

    private final DonatedScansService donatedScans;

    public MlErasedAccountJob(DonatedScansService donatedScans) {
        this.donatedScans = donatedScans;
    }

    @Scheduled(fixedDelayString = "PT5M")
    public void reportErasedAccounts() {
        donatedScans.reportErasedAccounts();
    }
}
