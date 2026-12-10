package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.Instant;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.audit.AuditTarget;

/** @param emailAddress resolved when read; the log itself holds only the account id */
public record AdminAuditEntryResponse(Long id, Instant at, Long userId, String emailAddress, String householdId,
        String householdName, AuditAction action, AuditOutcome outcome, int status, String reason,
        AuditCredential credential, AuditTarget targetType, String targetId, Map<String, Object> details) {

    public static AdminAuditEntryResponse fromEntity(AuditLogEntry entry) {
        var user = entry.getUser();
        var household = entry.getHousehold();
        return new AdminAuditEntryResponse(entry.getId(), entry.getAt(),
                user == null ? null : user.getUserId(), user == null ? null : user.getEmailAddress(),
                household == null ? null : household.getId(), household == null ? null : household.getName(),
                entry.getAction(), entry.getOutcome(), entry.getStatus(), entry.getReason(), entry.getCredential(),
                entry.getTargetType(), entry.getTargetId(), entry.getDetails());
    }
}
