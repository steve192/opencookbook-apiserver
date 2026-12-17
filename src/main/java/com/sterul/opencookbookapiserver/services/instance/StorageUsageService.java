package com.sterul.opencookbookapiserver.services.instance;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.repositories.DatabaseSizeRepository;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage.Disk;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage.Folder;
import com.sterul.opencookbookapiserver.services.instance.StorageUsage.Table;

import lombok.extern.slf4j.Slf4j;

/**
 * Measures the storage on start and when an administrator asks, and keeps the last measurement:
 * walking every image on each page view would cost more than the figures are worth.
 */
@Service
@Slf4j
public class StorageUsageService {

    private static final int LARGEST_TABLES = 5;

    private final Path imageDir;
    private final Path thumbnailDir;
    private final DatabaseSizeRepository database;
    private final TaskExecutor taskExecutor;
    private final Clock clock;
    private final AtomicReference<StorageUsage> lastMeasurement = new AtomicReference<>();

    public StorageUsageService(OpencookbookConfiguration configuration, DatabaseSizeRepository database,
            @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor, Clock clock) {
        this.imageDir = Path.of(configuration.getUploadDir()).toAbsolutePath().normalize();
        this.thumbnailDir = Path.of(configuration.getThumbnailDir()).toAbsolutePath().normalize();
        this.database = database;
        this.taskExecutor = taskExecutor;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void measureInBackground() {
        taskExecutor.execute(this::measure);
    }

    public Optional<StorageUsage> lastMeasurement() {
        return Optional.ofNullable(lastMeasurement.get());
    }

    /** One at a time, so a slower walk that started earlier cannot replace a newer result. */
    public synchronized void measure() {
        lastMeasurement.set(new StorageUsage(
                clock.instant(),
                partOrNull("image folder", () -> folder(imageDir, thumbnailDir)),
                partOrNull("thumbnail folder", () -> folder(thumbnailDir, imageDir)),
                partOrNull("database size", database::databaseBytes),
                partOrNull("largest tables", this::largestTables),
                partOrNull("disk", this::disk)));
    }

    private static <T> T partOrNull(String part, Callable<T> measurement) {
        try {
            return measurement.call();
        } catch (Exception e) {
            log.warn("Could not measure the {}", part, e);
            return null;
        }
    }

    /** @param otherFolder left out where it lies inside, as the thumbnails do by default */
    private static Folder folder(Path dir, Path otherFolder) throws IOException {
        var counter = new FolderCounter(dir, otherFolder);
        Files.walkFileTree(dir, counter);
        return new Folder(counter.files, counter.bytes);
    }

    private List<Table> largestTables() {
        return database.largestTables(LARGEST_TABLES).stream()
                .map(table -> new Table(table.name(), table.bytes()))
                .toList();
    }

    private Disk disk() throws IOException {
        var store = Files.getFileStore(imageDir);
        return new Disk(store.getUsableSpace(), store.getTotalSpace());
    }

    private static final class FolderCounter extends SimpleFileVisitor<Path> {

        private final Path dir;
        private final Path otherFolder;
        private long files;
        private long bytes;

        private FolderCounter(Path dir, Path otherFolder) {
            this.dir = dir;
            this.otherFolder = otherFolder;
        }

        @Override
        public FileVisitResult preVisitDirectory(Path subfolder, BasicFileAttributes attributes) {
            return subfolder.equals(otherFolder) && !subfolder.equals(dir)
                    ? FileVisitResult.SKIP_SUBTREE
                    : FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (attributes.isRegularFile()) {
                files++;
                bytes += attributes.size();
            }
            return FileVisitResult.CONTINUE;
        }

        /** An image deleted while the walk runs is simply no longer there; a missing folder is a failure. */
        @Override
        public FileVisitResult visitFileFailed(Path file, IOException failure) throws IOException {
            if (failure instanceof NoSuchFileException && !file.equals(dir)) {
                return FileVisitResult.CONTINUE;
            }
            throw failure;
        }
    }
}
