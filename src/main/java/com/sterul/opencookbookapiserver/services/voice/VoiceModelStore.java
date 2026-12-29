package com.sterul.opencookbookapiserver.services.voice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.VerifiedDownloads;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.languages.LanguageFiles;

import lombok.extern.slf4j.Slf4j;

/** Keeps the voice models of every language, so that apps get them from here and not from a stranger. */
@Service
@Slf4j
public class VoiceModelStore {

    private final Path folder;
    private final String sourceUrl;
    private final Map<String, VoiceModel> modelsByLanguage;
    private final VerifiedDownloads downloads;

    @Autowired
    public VoiceModelStore(OpencookbookConfiguration configuration, VerifiedDownloads downloads) {
        this(configuration, LanguageFiles.ofEveryLanguage("voice-model.json", VoiceModel.class), downloads);
    }

    public VoiceModelStore(OpencookbookConfiguration configuration, Map<String, VoiceModel> modelsByLanguage,
            VerifiedDownloads downloads) {
        this.folder = Path.of(configuration.getVoiceModels().getDirectory()).toAbsolutePath().normalize();
        this.sourceUrl = configuration.getVoiceModels().getSourceUrl();
        this.modelsByLanguage = modelsByLanguage;
        this.downloads = downloads;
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
        try {
            Files.createDirectories(folder);
            missing.forEach(this::download);
        } catch (IOException e) {
            log.warn("Could not store voice models in {}", folder, e);
        }
    }

    private Path archiveOf(VoiceModel model) {
        return folder.resolve(model.name() + ".zip");
    }

    private void download(VoiceModel model) {
        try {
            downloads.file(sourceUrl + "/" + model.name() + ".zip", model.sha256(), archiveOf(model));
            log.info("Downloaded voice model {}", model.name());
        } catch (IOException e) {
            log.warn("Could not download voice model {}, trying again later: {}", model.name(), e.toString());
        }
    }
}
