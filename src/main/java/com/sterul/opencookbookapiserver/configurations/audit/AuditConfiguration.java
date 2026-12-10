package com.sterul.opencookbookapiserver.configurations.audit;

import java.time.Clock;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;

/** One interceptor for every endpoint; only those annotated with {@code @Audited} are recorded. */
@Configuration
public class AuditConfiguration implements WebMvcConfigurer {

    private final AuditInterceptor interceptor;

    public AuditConfiguration(AuditLogService auditLog, AuditContext context, SignedInUserService signedInUser,
            Clock clock) {
        this.interceptor = new AuditInterceptor(auditLog, context, signedInUser, clock);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // First, so it completes for a request that a later interceptor refuses, such as the rate limiter.
        registry.addInterceptor(interceptor).order(Ordered.HIGHEST_PRECEDENCE);
    }
}
