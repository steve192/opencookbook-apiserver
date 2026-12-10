package com.sterul.opencookbookapiserver.configurations.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;

/** The change an endpoint makes; {@link AuditInterceptor} records each call of it (docs/audit-log.md). */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    AuditAction value();
}
