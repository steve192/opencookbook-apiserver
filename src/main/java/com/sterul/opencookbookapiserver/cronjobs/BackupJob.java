package com.sterul.opencookbookapiserver.cronjobs;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.services.backup.AutomaticBackups;
import com.sterul.opencookbookapiserver.services.backup.BackupService;

/** Takes the automatic backups, and clears away what only had to stay for a while. */
@EnableScheduling
@Configuration
public class BackupJob {

    private final AutomaticBackups automaticBackups;
    private final BackupService backups;

    public BackupJob(AutomaticBackups automaticBackups, BackupService backups) {
        this.automaticBackups = automaticBackups;
        this.backups = backups;
    }

    @Scheduled(cron = "0 * * * * *")
    public void takeBackupIfDue() {
        automaticBackups.takeIfDue();
    }

    @Scheduled(cron = "0 5 * * * *")
    public void deleteExpired() {
        backups.deleteExpired();
    }
}
