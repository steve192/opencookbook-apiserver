package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;

import jakarta.annotation.PostConstruct;

/** The stored recipe images as a backup reads and a restore replaces them. An image never changes under its name. */
@Component
class ImageFolder {

    private final Path images;
    private final Path thumbnails;
    private final Path staging;

    ImageFolder(OpencookbookConfiguration configuration) {
        this.images = Path.of(configuration.getUploadDir());
        this.thumbnails = Path.of(configuration.getThumbnailDir());
        this.staging = images.resolve(".restore");
    }

    Path fileOf(String uuid) {
        return images.resolve(uuid);
    }

    /** An empty folder on the disk of the images, so that adding them later only renames files. */
    Path createStaging() throws IOException {
        discardStaging();
        return Files.createDirectory(staging);
    }

    /** Also at the start, for a restore that was killed. */
    @PostConstruct
    void discardStaging() throws IOException {
        FileSystemUtils.deleteRecursively(staging);
    }

    /** Adds the staged images the work needs, and takes them out again when it fails. */
    void addStagedFor(BackupJobs.Work work) throws IOException {
        var added = new ArrayList<Path>();
        var done = false;
        try {
            for (var staged : Files.isDirectory(staging) ? filesIn(staging) : List.<Path>of()) {
                var target = images.resolve(staged.getFileName());
                if (!Files.exists(target)) {
                    Files.move(staged, target);
                    added.add(target);
                }
            }
            work.run();
            done = true;
        } finally {
            if (!done) {
                for (var image : added) {
                    Files.deleteIfExists(image);
                }
            }
        }
    }

    void keepOnly(Set<String> uuids) throws IOException {
        for (var folder : List.of(images, thumbnails)) {
            for (var file : filesIn(folder)) {
                if (!uuids.contains(file.getFileName().toString())) {
                    Files.delete(file);
                }
            }
        }
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }
}
