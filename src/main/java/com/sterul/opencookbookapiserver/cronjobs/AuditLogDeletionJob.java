package com.sterul.opencookbookapiserver.cronjobs;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.services.audit.AuditLogService;

import lombok.extern.slf4j.Slf4j;

/** Removes audit log entries older than a year. */
@EnableScheduling
@Configuration
@Slf4j
public class AuditLogDeletionJob {

    private final AuditLogService auditLog;

    public AuditLogDeletionJob(AuditLogService auditLog) {
        this.auditLog = auditLog;
    }

    @Scheduled(cron = "0 15 3 * * *")
    public void deleteExpiredEntries() {
        log.info("Deleted {} expired audit log entries", auditLog.deleteExpired());
    }
}
