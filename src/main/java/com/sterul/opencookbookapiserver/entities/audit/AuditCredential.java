package com.sterul.opencookbookapiserver.entities.audit;

/** How the caller proved who they are. */
public enum AuditCredential {
    /** A signed-in session of the app or the admin panel. */
    SESSION,
    /** An api key, such as the Home Assistant integration's. */
    API_KEY,
    NONE
}
