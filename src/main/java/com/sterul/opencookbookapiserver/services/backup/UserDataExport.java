package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.repositories.RecipeImageRepository;
import com.sterul.opencookbookapiserver.repositories.UserDataRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/** Writes everything about one person: a JSON file per kind of data, and their images. */
@Component
class UserDataExport {

    private final UserDataRepository data;
    private final UserRepository users;
    private final RecipeImageRepository imageRepository;
    private final ImageFolder images;

    UserDataExport(UserDataRepository data, UserRepository users, RecipeImageRepository imageRepository,
            ImageFolder images) {
        this.data = data;
        this.users = users;
        this.imageRepository = imageRepository;
        this.images = images;
    }

    /** All files show the same moment. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void write(Long userId, BackupWriter backup) throws IOException {
        for (var kind : data.kinds()) {
            backup.add(kind + ".json", entry -> writeRows(kind, userId, entry));
        }
        for (var image : imageRepository.findAllByOwner(users.getReferenceById(userId))) {
            backup.addImage(images.fileOf(image.getUuid()));
        }
    }

    private void writeRows(String kind, Long userId, OutputStream entry) throws IOException {
        try (var rows = data.read(kind, userId)) {
            write(entry, "[");
            var separator = "\n";
            for (var row : (Iterable<String>) rows::iterator) {
                write(entry, separator + row);
                separator = ",\n";
            }
            write(entry, "\n]\n");
        }
    }

    private static void write(OutputStream entry, String json) throws IOException {
        entry.write(json.getBytes(StandardCharsets.UTF_8));
    }
}
