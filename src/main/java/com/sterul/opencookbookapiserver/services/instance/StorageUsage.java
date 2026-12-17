package com.sterul.opencookbookapiserver.services.instance;

import java.time.Instant;
import java.util.List;

/**
 * What the instance stores and how much room is left, as measured at one moment.
 * A part that could not be measured is null.
 *
 * @param disk the disk holding the recipe images
 * @param largestTables biggest first
 */
public record StorageUsage(
        Instant measuredAt,
        Folder images,
        Folder thumbnails,
        Long databaseBytes,
        List<Table> largestTables,
        Disk disk) {

    public record Folder(long files, long bytes) {
    }

    /** @param bytes including the table's indexes */
    public record Table(String name, long bytes) {
    }

    /** @param usableBytes what this server may still write there */
    public record Disk(long usableBytes, long totalBytes) {
    }
}
