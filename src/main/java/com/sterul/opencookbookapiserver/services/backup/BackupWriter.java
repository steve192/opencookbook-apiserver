package com.sterul.opencookbookapiserver.services.backup;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

import lombok.extern.slf4j.Slf4j;
import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.EncryptionMethod;

/** Writes one backup file, entry by entry. {@link BackupReader} is its counterpart. */
@Slf4j
class BackupWriter implements AutoCloseable {

    static final String MANIFEST = "backup.json";
    static final String DATABASE = "database.dump";
    static final String IMAGES = "images/";

    private final ZipOutputStream zip;
    private final boolean encrypted;

    /** Writes the content of an entry to the stream it is given, and leaves that open. */
    interface EntryContent {
        void writeTo(OutputStream entry) throws IOException;
    }

    BackupWriter(Path file, @Nullable String password) throws IOException {
        encrypted = password != null;
        zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(file)),
                encrypted ? password.toCharArray() : null);
    }

    /** Never encrypted: the list of backups shows it without asking for a password. */
    void addManifest(BackupManifest manifest) throws IOException {
        entry(parameters(MANIFEST, false), entry -> entry.write(manifest.toJson()));
    }

    void add(String name, EntryContent content) throws IOException {
        entry(parameters(name, encrypted), content);
    }

    /** Leaves out an image deleted since its name was read. */
    void addImage(Path image) throws IOException {
        try (var stored = Files.newInputStream(image)) {
            add(IMAGES + image.getFileName(), stored::transferTo);
        } catch (NoSuchFileException _) {
            log.warn("Image {} has no file; the backup goes without it", image.getFileName());
        }
    }

    private void entry(ZipParameters parameters, EntryContent content) throws IOException {
        zip.putNextEntry(parameters);
        content.writeTo(zip);
        zip.closeEntry();
    }

    private static ZipParameters parameters(String name, boolean encrypted) {
        var parameters = new ZipParameters();
        parameters.setFileNameInZip(name);
        // Dumps and images are compressed already.
        parameters.setCompressionLevel(CompressionLevel.FASTEST);
        parameters.setEncryptFiles(encrypted);
        parameters.setEncryptionMethod(encrypted ? EncryptionMethod.AES : EncryptionMethod.NONE);
        parameters.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
        return parameters;
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }
}
