package com.sterul.opencookbookapiserver.services.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;

/** Reads a backup file written by {@link BackupWriter}, wherever it has been in the meantime. */
class BackupReader implements AutoCloseable {

    private static final Pattern IMAGE = Pattern.compile(Pattern.quote(BackupWriter.IMAGES)
            + "(\\p{XDigit}{8}(?:-\\p{XDigit}{4}){3}-\\p{XDigit}{12})");

    private final ZipFile zip;

    BackupReader(Path file) {
        zip = new ZipFile(file.toFile());
    }

    BackupManifest manifest() throws IOException {
        try (var entry = zip.getInputStream(required(BackupWriter.MANIFEST))) {
            return BackupManifest.readFrom(entry);
        }
    }

    boolean isEncrypted() throws IOException {
        return zip.isEncrypted();
    }

    /** Checks the start of the content only, so it is quick. */
    void unlock(@Nullable String password) throws IOException {
        if (password == null && isEncrypted()) {
            throw new BackupException("The backup needs its password");
        }
        zip.setPassword(password == null ? null : password.toCharArray());
        try (var database = openDatabase()) {
            database.read();
        } catch (ZipException e) {
            throw new BackupException(e.getType() == ZipException.Type.WRONG_PASSWORD
                    ? "The password is wrong" : "The backup is damaged", e);
        }
    }

    /** Reads the whole dump: a damaged one must be noticed before any of it replaces the database. */
    void verifyDatabase() throws IOException {
        try (var database = openDatabase()) {
            database.transferTo(OutputStream.nullOutputStream());
        }
    }

    InputStream openDatabase() throws IOException {
        return zip.getInputStream(required(BackupWriter.DATABASE));
    }

    /** @return the names of the images, now files in the folder */
    Set<String> extractImages(Path folder) throws IOException {
        var names = new HashSet<String>();
        for (var header : zip.getFileHeaders()) {
            var image = IMAGE.matcher(header.getFileName());
            if (image.matches()) {
                try (var entry = zip.getInputStream(header)) {
                    Files.copy(entry, folder.resolve(image.group(1)));
                }
                names.add(image.group(1));
            }
        }
        return names;
    }

    private FileHeader required(String name) throws IOException {
        var header = zip.getFileHeader(name);
        if (header == null) {
            throw new BackupException("The file is not a CookPal backup");
        }
        return header;
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }
}
