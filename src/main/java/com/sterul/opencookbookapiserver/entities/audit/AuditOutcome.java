package com.sterul.opencookbookapiserver.entities.audit;

import org.springframework.http.HttpStatusCode;

public enum AuditOutcome {
    SUCCEEDED,
    /** The caller's request was refused (4xx). */
    REFUSED,
    /** The server could not carry it out (5xx). */
    FAILED;

    public static AuditOutcome of(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return FAILED;
        }
        return status.is4xxClientError() ? REFUSED : SUCCEEDED;
    }
}
