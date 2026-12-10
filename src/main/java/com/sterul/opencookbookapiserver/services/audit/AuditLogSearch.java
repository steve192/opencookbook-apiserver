package com.sterul.opencookbookapiserver.services.audit;

import java.time.Instant;
import java.util.Set;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;

/**
 * What an administrator looks for in the log; an empty or null part does not narrow it.
 *
 * @param text a target id or a reason, as written
 */
public record AuditLogSearch(@Nullable Set<AuditAction> actions, @Nullable Set<AuditOutcome> outcomes,
        @Nullable Set<AuditCredential> credentials, @Nullable Set<Long> userIds, @Nullable Instant from,
        @Nullable Instant to, @Nullable String text) {

    Specification<AuditLogEntry> toSpecification() {
        var written = text == null || text.isBlank() ? null : text.strip();
        return Specification.allOf(
                oneOf(actions, (entry, query, builder) -> entry.get("action").in(actions)),
                oneOf(outcomes, (entry, query, builder) -> entry.get("outcome").in(outcomes)),
                oneOf(credentials, (entry, query, builder) -> entry.get("credential").in(credentials)),
                oneOf(userIds, (entry, query, builder) -> entry.get("user").get("userId").in(userIds)),
                given(from, (entry, query, builder) -> builder.greaterThanOrEqualTo(entry.get("at"), from)),
                given(to, (entry, query, builder) -> builder.lessThan(entry.get("at"), to)),
                given(written, (entry, query, builder) -> builder.or(
                        builder.equal(entry.get("targetId"), written), builder.equal(entry.get("reason"), written))));
    }

    private static Specification<AuditLogEntry> oneOf(@Nullable Set<?> values, Specification<AuditLogEntry> narrowing) {
        return values == null || values.isEmpty() ? Specification.unrestricted() : narrowing;
    }

    private static Specification<AuditLogEntry> given(@Nullable Object filter, Specification<AuditLogEntry> narrowing) {
        return filter == null ? Specification.unrestricted() : narrowing;
    }
}
