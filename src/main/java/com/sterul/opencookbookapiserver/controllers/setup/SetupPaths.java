package com.sterul.opencookbookapiserver.controllers.setup;

/** Where a new instance gets its first administrator or a backup. Public: nobody can sign in before it is done. */
public final class SetupPaths {

    public static final String BASE = "/api/v1/setup";

    public static final String BACKUPS = BASE + "/backups";

    private SetupPaths() {
    }
}
