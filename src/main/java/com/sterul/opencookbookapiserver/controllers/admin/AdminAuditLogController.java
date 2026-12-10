package com.sterul.opencookbookapiserver.controllers.admin;

import java.time.Instant;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminAuditEntryResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminAuditStatisticsResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.audit.AuditLogSearch;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;
import com.sterul.opencookbookapiserver.services.audit.AuditStatistics;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Reading the audit log; nothing writes it but the server itself (docs/audit-log.md). */
@RestController
@RequestMapping(AdminPaths.BASE + "/audit-log")
@Tag(name = "Audit log", description = "Every change made through the API, and how it ended")
public class AdminAuditLogController {

    private static final Set<String> SORTABLE = Set.of("at", "action", "outcome", "status", "reason", "credential",
            "targetType", "targetId");

    private final AuditLogService auditLog;
    private final AuditStatistics statistics;

    public AdminAuditLogController(AuditLogService auditLog, AuditStatistics statistics) {
        this.auditLog = auditLog;
        this.statistics = statistics;
    }

    @Operation(summary = "Entries matching every filter given, a page at a time, newest first unless sorted otherwise",
            description = "A filter of several values, comma separated, matches any of them.")
    @GetMapping
    public PagedModel<AdminAuditEntryResponse> search(@RequestParam(name = "action", required = false) Set<AuditAction> actions,
            @RequestParam(name = "outcome", required = false) Set<AuditOutcome> outcomes,
            @RequestParam(name = "credential", required = false) Set<AuditCredential> credentials,
            @RequestParam(name = "userId", required = false) Set<Long> userIds,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(name = "q", required = false) String text,
            @PageableDefault(size = 50, sort = "at", direction = Sort.Direction.DESC) Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!SORTABLE.contains(order.getProperty())) {
                throw new ApiException(ApiErrorCode.VALIDATION_FAILED, "Cannot sort by " + order.getProperty());
            }
        });
        var search = new AuditLogSearch(actions, outcomes, credentials, userIds, from, to, text);
        return new PagedModel<>(auditLog.search(search, pageable).map(AdminAuditEntryResponse::fromEntity));
    }

    @Operation(summary = "Who changed things recently, how often, and what went wrong")
    @GetMapping("/statistics")
    public AdminAuditStatisticsResponse statistics() {
        return AdminAuditStatisticsResponse.of(statistics.overview());
    }
}
