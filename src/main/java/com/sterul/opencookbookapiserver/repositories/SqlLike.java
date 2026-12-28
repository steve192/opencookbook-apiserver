package com.sterul.opencookbookapiserver.repositories;

/** Text for a LIKE pattern that names {@code escape '!'}. */
public final class SqlLike {

    private SqlLike() {
    }

    /** What somebody typed, without the characters LIKE gives a meaning. */
    public static String literally(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
