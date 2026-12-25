package com.sterul.opencookbookapiserver.services.backup;

/** A backup or restore that could not be done, with a reason an administrator can act on. */
public class BackupException extends RuntimeException {

    public BackupException(String reason) {
        super(reason);
    }

    public BackupException(String reason, Throwable cause) {
        super(reason, cause);
    }
}
