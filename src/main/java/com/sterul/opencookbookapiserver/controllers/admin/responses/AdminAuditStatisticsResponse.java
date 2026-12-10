package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.util.List;

import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;

public record AdminAuditStatisticsResponse(long peopleToday, long peopleLast7Days, long peopleLast30Days, long changes,
        long refused, long failed, List<AdminCountResponse> changesPerDay, List<AdminCountResponse> byCredential,
        List<AdminCountResponse> actions, List<AdminCountResponse> reasons, List<AdminCountResponse> failingActions) {

    public static AdminAuditStatisticsResponse of(AuditStatistics.Overview overview) {
        var outcomes = overview.changesByOutcome();
        return new AdminAuditStatisticsResponse(overview.peopleToday(), overview.peopleLast7Days(),
                overview.peopleLast30Days(), outcomes.values().stream().mapToLong(Long::longValue).sum(),
                outcomes.get(AuditOutcome.REFUSED), outcomes.get(AuditOutcome.FAILED),
                AdminCountResponse.of(overview.changesPerDay()), AdminCountResponse.of(overview.byCredential()),
                AdminCountResponse.of(overview.actions()), AdminCountResponse.of(overview.reasons()),
                AdminCountResponse.of(overview.failingActions()));
    }
}
