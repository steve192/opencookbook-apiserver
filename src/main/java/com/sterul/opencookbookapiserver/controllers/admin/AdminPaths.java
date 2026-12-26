package com.sterul.opencookbookapiserver.controllers.admin;

/** Where every admin controller lives, as the security rules and AccessRuleArchitectureTest expect. */
public final class AdminPaths {

    public static final String BASE = "/api/v1/admin";

    static final String BACKUPS = BASE + "/backups";

    /** Below {@link #BACKUPS}. */
    static final String BACKUP_FILE = "/{id}/file";

    /** A POST the browser sends itself, so that it saves the file as it arrives. */
    public static final String BACKUP_DOWNLOAD = BACKUPS + BACKUP_FILE;

    private AdminPaths() {
    }
}
