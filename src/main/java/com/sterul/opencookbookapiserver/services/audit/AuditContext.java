package com.sterul.opencookbookapiserver.services.audit;

import java.util.Optional;

import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.household.Household;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Where the code handling a request adds what explains its outcome to the request's audit entry. Outside a request,
 * in a scheduled job, it does nothing: only people's changes are audited.
 */
@Component
public class AuditContext {

    private static final String FACTS = AuditContext.class.getName() + ".facts";

    /** For a request made before anybody is signed in, such as signing in. */
    public void actor(CookpalUser user) {
        facts().ifPresent(facts -> facts.actor(user));
    }

    /** For an account created in the running transaction: a rolled back one cannot be referenced. */
    public void actorOnceCommitted(CookpalUser user) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                actor(user);
            }
        });
    }

    public void household(Household household) {
        facts().ifPresent(facts -> facts.household(household));
    }

    /** The entity acted on, of the type its action names, where the path does not name it, such as one just created. */
    public void target(@Nullable Object id) {
        if (id != null) {
            facts().ifPresent(facts -> facts.target(String.valueOf(id)));
        }
    }

    /** A null value is left out. */
    public void put(AuditDetail detail, @Nullable Object value) {
        if (value != null) {
            facts().ifPresent(facts -> facts.put(detail, value));
        }
    }

    public void count(AuditDetail detail) {
        facts().ifPresent(facts -> facts.count(detail));
    }

    public AuditFacts factsOf(HttpServletRequest request) {
        var facts = request.getAttribute(FACTS);
        return facts instanceof AuditFacts known ? known : new AuditFacts();
    }

    private static Optional<AuditFacts> facts() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return Optional.empty();
        }
        var facts = attributes.getAttribute(FACTS, RequestAttributes.SCOPE_REQUEST);
        if (facts instanceof AuditFacts known) {
            return Optional.of(known);
        }
        var started = new AuditFacts();
        attributes.setAttribute(FACTS, started, RequestAttributes.SCOPE_REQUEST);
        return Optional.of(started);
    }
}
