package com.sterul.opencookbookapiserver.configurations.audit;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatusCode;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.sterul.opencookbookapiserver.configurations.apikeys.ApiKeyAuthenticationToken;
import com.sterul.opencookbookapiserver.controllers.errors.ApiExceptionHandler;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/** Records every call of an {@link Audited} endpoint once it has completed, whatever its outcome. */
@Slf4j
public class AuditInterceptor implements HandlerInterceptor {

    // A path segment is what the caller typed: only a number, UUID or ISO date is kept as a target.
    private static final Pattern ID_SHAPE =
            Pattern.compile("\\d{1,19}|\\d{4}-\\d{2}-\\d{2}|\\p{XDigit}{8}(-\\p{XDigit}{4}){3}-\\p{XDigit}{12}");

    private final AuditLogService auditLog;
    private final AuditContext context;
    private final SignedInUserService signedInUser;
    private final Clock clock;

    public AuditInterceptor(AuditLogService auditLog, AuditContext context, SignedInUserService signedInUser,
            Clock clock) {
        this.auditLog = auditLog;
        this.context = context;
        this.signedInUser = signedInUser;
        this.clock = clock;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception exception) {
        if (!(handler instanceof HandlerMethod method) || !method.hasMethodAnnotation(Audited.class)) {
            return;
        }
        var action = method.getMethodAnnotation(Audited.class).value();
        try {
            auditLog.record(entryOf(action, request, response.getStatus()));
        } catch (RuntimeException failure) {
            // The change itself is done; a lost entry must not turn it into an error.
            log.warn("Could not record {} in the audit log", action, failure);
        }
    }

    private AuditLogEntry entryOf(AuditAction action, HttpServletRequest request, int status) {
        var facts = context.factsOf(request);
        var outcome = AuditOutcome.of(HttpStatusCode.valueOf(status));
        return AuditLogEntry.builder()
                .at(clock.instant())
                .user(facts.getActor() != null ? facts.getActor() : signedInUser.find().orElse(null))
                .household(facts.getHousehold())
                .action(action)
                .outcome(outcome)
                .status(status)
                .reason(outcome == AuditOutcome.SUCCEEDED ? null : reasonOf(request))
                .credential(credential())
                .targetType(action.getTarget())
                .targetId(pathTarget(action, request).orElse(facts.getTargetId()))
                .details(facts.getDetails())
                .build();
    }

    private static String reasonOf(HttpServletRequest request) {
        return request.getAttribute(ApiExceptionHandler.ERROR_CODE_ATTRIBUTE) instanceof String code ? code : null;
    }

    private AuditCredential credential() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof ApiKeyAuthenticationToken) {
            return AuditCredential.API_KEY;
        }
        return signedInUser.isSignedIn() ? AuditCredential.SESSION : AuditCredential.NONE;
    }

    private static Optional<String> pathTarget(AuditAction action, HttpServletRequest request) {
        if (action.getTargetVariable() == null) {
            return Optional.empty();
        }
        @SuppressWarnings("unchecked")
        var variables = (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        return Optional.ofNullable(variables)
                .map(known -> known.get(action.getTargetVariable()))
                .filter(value -> ID_SHAPE.matcher(value).matches());
    }
}
