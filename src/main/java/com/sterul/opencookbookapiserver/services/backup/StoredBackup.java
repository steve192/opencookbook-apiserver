package com.sterul.opencookbookapiserver.services.backup;

import java.nio.file.Path;

/** @param id its file name without the ending */
public record StoredBackup(String id, BackupOrigin origin, BackupManifest manifest, boolean encrypted, long bytes,
        Path file) {
}
