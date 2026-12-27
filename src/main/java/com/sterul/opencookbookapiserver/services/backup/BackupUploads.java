package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;

/** Backups sent back to the server, in pieces small enough for any proxy in between. */
@Service
public class BackupUploads {

    private final BackupStore store;

    public BackupUploads(BackupStore store) {
        this.store = store;
    }

    public UUID start() throws IOException {
        var id = UUID.randomUUID();
        Files.createFile(store.unfinished(id));
        return id;
    }

    /** @param offset where the piece begins; a piece sent again replaces what its first try left */
    public void append(UUID id, long offset, InputStream piece) throws IOException {
        try (var file = Files.newByteChannel(started(id), StandardOpenOption.WRITE)) {
            if (offset < 0 || offset > file.size()) {
                throw ApiException.withReason(ApiErrorCode.CONFLICT, "A piece of the upload is missing", null);
            }
            file.truncate(offset).position(offset);
            piece.transferTo(Channels.newOutputStream(file));
        }
    }

    /** Offers the uploaded backup for restoring; a file that is none is thrown away. */
    public StoredBackup complete(UUID id) throws IOException {
        var upload = started(id);
        try {
            requireRestorable(upload);
            return store.publish(upload, BackupOrigin.UPLOADED);
        } finally {
            Files.deleteIfExists(upload);
        }
    }

    private void requireRestorable(Path upload) {
        try (var backup = new BackupReader(upload)) {
            RestoreService.requireWholeInstance(backup.manifest());
        } catch (IOException e) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED, "The file is not a CookPal backup", e);
        } catch (BackupException e) {
            throw ApiException.withReason(ApiErrorCode.VALIDATION_FAILED, e.getMessage(), e);
        }
    }

    private Path started(UUID id) throws IOException {
        var upload = store.unfinished(id);
        if (!Files.exists(upload)) {
            throw new ElementNotFound();
        }
        return upload;
    }
}
