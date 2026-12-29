package com.sterul.opencookbookapiserver.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

/** Files this server gets from elsewhere, however large. */
@Component
public class VerifiedDownloads {

    private static final Timeout TIMEOUT = Timeout.ofSeconds(30);
    private static final int MOST_BYTES_OF_TEXT = 64 * 1024;

    private interface Reader<T> {

        T read(HttpEntity content) throws IOException;
    }

    /** For small ones: longer text is refused. */
    public String text(String url) throws IOException {
        return get(url, content -> {
            var bytes = content.getContent().readNBytes(MOST_BYTES_OF_TEXT + 1);
            if (bytes.length > MOST_BYTES_OF_TEXT) {
                throw new IOException("Longer than " + MOST_BYTES_OF_TEXT + " bytes");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        });
    }

    /** Only a complete file with the expected checksum gets the target's name. */
    public void file(String url, String expectedSha256, Path target) throws IOException {
        var unfinished = target.resolveSibling(target.getFileName() + ".part");
        try {
            var sha256 = get(url, content -> {
                try (var file = new DigestOutputStream(Files.newOutputStream(unfinished), sha256())) {
                    content.writeTo(file);
                    return HexFormat.of().formatHex(file.getMessageDigest().digest());
                }
            });
            if (!sha256.equals(expectedSha256)) {
                throw new IOException("Unexpected checksum " + sha256);
            }
            Files.move(unfinished, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }

    private static <T> T get(String url, Reader<T> reader) throws IOException {
        try (var client = client()) {
            return client.execute(new HttpGet(url), response -> {
                if (response.getCode() != HttpStatus.SC_OK) {
                    throw new IOException("Answered with status " + response.getCode());
                }
                return reader.read(response.getEntity());
            });
        }
    }

    private static CloseableHttpClient client() {
        return HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(TIMEOUT).build())
                        .build())
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(TIMEOUT).build())
                .build();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
