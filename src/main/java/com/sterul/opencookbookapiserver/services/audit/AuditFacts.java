package com.sterul.opencookbookapiserver.services.audit;

import java.util.LinkedHashMap;
import java.util.Map;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/** What the code handling one request told {@link AuditContext}. */
@Getter
@Slf4j
public class AuditFacts {

    private CookpalUser actor;
    private Household household;
    private String targetId;
    private final Map<String, Object> details = new LinkedHashMap<>();

    void actor(CookpalUser user) {
        actor = user;
    }

    void household(Household inHousehold) {
        household = inHousehold;
    }

    void target(String id) {
        targetId = id;
    }

    /** A value the detail does not admit is left out: what it would record cannot be trusted to be harmless. */
    void put(AuditDetail detail, Object value) {
        detail.admit(value).ifPresentOrElse(admitted -> details.put(detail.name(), admitted),
                () -> log.warn("Leaving {} out of the audit entry: not a value it admits", detail));
    }

    void count(AuditDetail detail) {
        if (!detail.isCount()) {
            log.warn("Leaving {} out of the audit entry: it is not a count", detail);
            return;
        }
        details.merge(detail.name(), 1L, (counted, one) -> ((Number) counted).longValue() + 1);
    }
}
