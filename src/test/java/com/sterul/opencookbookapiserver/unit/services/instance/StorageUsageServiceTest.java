package com.sterul.opencookbookapiserver.unit.services.instance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.task.SyncTaskExecutor;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.repositories.DatabaseSizeRepository;
import com.sterul.opencookbookapiserver.repositories.projections.TableSize;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage.Folder;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage.Table;
import com.sterul.opencookbookapiserver.services.instance.StorageUsageService;

class StorageUsageServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @TempDir
    Path images;
    @TempDir
    Path thumbnails;

    private final DatabaseSizeRepository database = mock(DatabaseSizeRepository.class);

    private StorageUsageService cut() {
        return cut(thumbnails);
    }

    private StorageUsageService cut(Path thumbnailDir) {
        var configuration = new OpencookbookConfiguration();
        configuration.setUploadDir(images.toString());
        configuration.setThumbnailDir(thumbnailDir.toString());
        return new StorageUsageService(configuration, database, new SyncTaskExecutor(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static StorageUsage measure(StorageUsageService service) {
        service.measure();
        return service.lastMeasurement().orElseThrow();
    }

    @Test
    void everyPartIsMeasured() throws IOException {
        Files.write(images.resolve("a"), new byte[300]);
        Files.createDirectories(images.resolve("nested"));
        Files.write(images.resolve("nested").resolve("b"), new byte[200]);
        Files.write(thumbnails.resolve("a"), new byte[40]);
        when(database.databaseBytes()).thenReturn(9000L);
        when(database.largestTables(anyInt())).thenReturn(List.of(new TableSize("recipe", 4000)));

        var usage = measure(cut());

        assertEquals(NOW, usage.measuredAt());
        assertEquals(new Folder(2, 500), usage.images());
        assertEquals(new Folder(1, 40), usage.thumbnails());
        assertEquals(9000L, usage.databaseBytes());
        assertEquals(List.of(new Table("recipe", 4000)), usage.largestTables());
        assertTrue(usage.disk().totalBytes() >= usage.disk().usableBytes());
    }

    @Test
    void thumbnailsInsideTheImageFolderAreOnlyCountedAsThumbnails() throws IOException {
        var nestedThumbnails = Files.createDirectories(images.resolve("thumbnails"));
        Files.write(images.resolve("a"), new byte[300]);
        Files.write(nestedThumbnails.resolve("a"), new byte[40]);

        var usage = measure(cut(nestedThumbnails));

        assertEquals(new Folder(1, 300), usage.images());
        assertEquals(new Folder(1, 40), usage.thumbnails());
    }

    @Test
    void aFolderThatIsGoneIsNotMeasured() {
        var usage = measure(cut(thumbnails.resolve("never-created")));

        assertNull(usage.thumbnails());
        assertEquals(new Folder(0, 0), usage.images());
    }

    @Test
    void aPartThatFailsIsLeftOutAndTheRestStillMeasured() {
        when(database.databaseBytes()).thenThrow(new IllegalStateException("database is down"));
        when(database.largestTables(anyInt())).thenThrow(new IllegalStateException("database is down"));

        var usage = measure(cut());

        assertNull(usage.databaseBytes());
        assertNull(usage.largestTables());
        assertEquals(new Folder(0, 0), usage.images());
        assertNotNull(usage.disk());
    }

    @Test
    void nothingIsKnownUntilTheFirstMeasurement() {
        var service = cut();

        assertTrue(service.lastMeasurement().isEmpty());
        service.measureInBackground();
        assertEquals(NOW, service.lastMeasurement().orElseThrow().measuredAt());
    }
}
