package com.sterul.opencookbookapiserver.services.audit;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A fact an audit entry may carry, with the only kind of value it admits. There is no kind for text a person wrote,
 * so none can reach the log.
 */
public enum AuditDetail {
    /** Whether a recipe import was a link or a text. */
    INPUT(Kind.ENUM),
    HOST(Kind.HOST),
    IMPORTER(Kind.CODE),
    /** Whether an import was saved, rather than opened as a draft. */
    SAVED(Kind.FLAG),
    INGREDIENT_ENTRY(Kind.ENUM),
    MUTED(Kind.FLAG),
    ITEMS_ADDED(Kind.COUNT),
    ITEMS_ADDED_FROM_SUGGESTION(Kind.COUNT),
    ITEMS_ADDED_FOR_MEAL(Kind.COUNT),
    ITEMS_ADDED_FOR_RECIPE(Kind.COUNT),
    ITEMS_BOUGHT(Kind.COUNT),
    ITEMS_RESTORED(Kind.COUNT),
    ITEMS_REMOVED(Kind.COUNT),
    ITEMS_EDITED(Kind.COUNT),
    MEALS_RECIPE(Kind.COUNT),
    MEALS_LEFTOVER(Kind.COUNT),
    MEALS_QUICK(Kind.COUNT),
    DAYS(Kind.COUNT),
    BACKUP_CONTENT(Kind.ENUM),
    PAGES(Kind.COUNT),
    LINES(Kind.COUNT),
    ENABLED(Kind.FLAG),
    FEATURE(Kind.ENUM),
    AUDIENCE(Kind.ENUM);

    private final Kind kind;

    AuditDetail(Kind kind) {
        this.kind = kind;
    }

    /** As stored; empty for a value of any other kind. */
    Optional<Object> admit(Object value) {
        if (!kind.admits(value)) {
            return Optional.empty();
        }
        return Optional.of(value instanceof Enum<?> constant ? constant.name() : value);
    }

    boolean isCount() {
        return kind == Kind.COUNT;
    }

    private enum Kind {
        ENUM, COUNT, FLAG, HOST, CODE;

        private static final Pattern HOSTNAME = Pattern.compile("[a-z0-9._:\\[\\]-]{1,253}");
        private static final Pattern CODE_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_]{0,63}");

        boolean admits(Object value) {
            return switch (this) {
                case ENUM -> value instanceof Enum<?>;
                case COUNT -> (value instanceof Integer || value instanceof Long) && ((Number) value).longValue() >= 0;
                case FLAG -> value instanceof Boolean;
                case HOST -> value instanceof String host && HOSTNAME.matcher(host).matches();
                case CODE -> value instanceof String code && CODE_NAME.matcher(code).matches();
            };
        }
    }
}
