package com.sterul.opencookbookapiserver.services.backup;

import java.util.Locale;
import java.util.stream.Stream;

/** How a backup came into the backup folder, as its file name says. */
public enum BackupOrigin {
    MANUAL,
    AUTOMATIC,
    /** Also a file somebody copied into the folder. */
    UPLOADED;

    private static final String FILE_PREFIX = "cookpal-";

    String filePrefix() {
        return FILE_PREFIX + name().toLowerCase(Locale.ROOT) + "-";
    }

    static BackupOrigin ofFile(String fileName) {
        return Stream.of(values()).filter(origin -> fileName.startsWith(origin.filePrefix())).findFirst()
                .orElse(UPLOADED);
    }
}
