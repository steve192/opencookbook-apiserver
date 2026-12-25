package com.sterul.opencookbookapiserver.entities.backup;

public enum BackupContent {
    DATABASE,
    DATABASE_AND_IMAGES,
    /** Everything about one person, to answer their access request. */
    USER_DATA;

    /** Whether it holds the whole database, so the instance can be restored from it. */
    public boolean isRestorable() {
        return this != USER_DATA;
    }
}
