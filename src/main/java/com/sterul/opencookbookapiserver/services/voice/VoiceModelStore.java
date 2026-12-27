package com.sterul.opencookbookapiserver.services.voice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.languages.LanguageFiles;

import lombok.extern.slf4j.Slf4j;

/** Keeps the voice models of every language, so that apps get them from here and not from a stranger. */
@Service
@Slf4j
public class VoiceModelStore {

    private static final Timeout TIMEOUT = Timeout.ofSeconds(30);

    private final Path folder;
    private final String sourceUrl;
    private final Map<String, VoiceModel> modelsByLanguage;

    @Autowired
    public VoiceModelStore(OpencookbookConfiguration configuration) {
        this(configuration, LanguageFiles.ofEveryLanguage("voice-model.json", VoiceModel.class));
    }

    public VoiceModelStore(OpencookbookConfiguration configuration, Map<String, VoiceModel> modelsByLanguage) {
        this.folder = Path.of(configuration.getVoiceModels().getDirectory()).toAbsolutePath().normalize();
        this.sourceUrl = configuration.getVoiceModels().getSourceUrl();
        this.modelsByLanguage = modelsByLanguage;
    }

    public Path archive(String language) {
        var model = modelsByLanguage.get(language);
        if (model == null) {
            throw new ElementNotFound();
        }
        var archive = archiveOf(model);
        if (!Files.exists(archive)) {
            throw new ApiException(ApiErrorCode.TEMPORARILY_UNAVAILABLE, "Voice model " + model.name() + " is not downloaded yet");
        }
        return archive;
    }

    public synchronized void downloadMissing() {
        var missing = modelsByLanguage.values().stream().filter(model -> !Files.exists(archiveOf(model))).toList();
        if (missing.isEmpty()) {
            return;
        }
        try (var client = HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(TIMEOUT).build())
                        .build())
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(TIMEOUT).build())
                .build()) {
            Files.createDirectories(folder);
            missing.forEach(model -> download(model, client));
        } catch (IOException e) {
            log.warn("Could not store voice models in {}", folder, e);
        }
    }

    private Path archiveOf(VoiceModel model) {
        return folder.resolve(model.name() + ".zip");
    }

    private void download(VoiceModel model, CloseableHttpClient client) {
        // Only a complete, verified download gets the archive's name.
        var unfinished = folder.resolve(model.name() + ".part");
        try {
            var sha256 = client.execute(new HttpGet(sourceUrl + "/" + model.name() + ".zip"), response -> {
                if (response.getCode() != HttpStatus.SC_OK) {
                    throw new IOException("Answered with status " + response.getCode());
                }
                try (var file = new DigestOutputStream(Files.newOutputStream(unfinished), sha256())) {
                    response.getEntity().writeTo(file);
                    return HexFormat.of().formatHex(file.getMessageDigest().digest());
                }
            });
            if (!sha256.equals(model.sha256())) {
                throw new IOException("Unexpected checksum " + sha256);
            }
            Files.move(unfinished, archiveOf(model), StandardCopyOption.ATOMIC_MOVE);
            log.info("Downloaded voice model {}", model.name());
        } catch (IOException e) {
            log.warn("Could not download voice model {}, trying again later: {}", model.name(), e.toString());
            deleteQuietly(unfinished);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete {}", file, e);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
