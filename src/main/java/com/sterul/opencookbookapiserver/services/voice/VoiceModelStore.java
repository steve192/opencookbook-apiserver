package com.sterul.opencookbookapiserver.services.voice;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.BackgroundUpdate;
import com.sterul.opencookbookapiserver.services.VerifiedDownloads;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.languages.LanguageFiles;

import lombok.extern.slf4j.Slf4j;

/** Keeps the voice models of every language, so that apps get them from here and not from a stranger. */
@Service
@Slf4j
public class VoiceModelStore {

    /** @param bytes null while it is not downloaded */
    public record StoredModel(String language, String name, Long bytes) {
    }

    private final Path folder;
    private final String sourceUrl;
    private final Map<String, VoiceModel> modelsByLanguage;
    private final VerifiedDownloads downloads;
    private final TaskExecutor taskExecutor;
    private final BackgroundUpdate update;

    @Autowired
    public VoiceModelStore(OpencookbookConfiguration configuration, VerifiedDownloads downloads,
            @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor, Clock clock) {
        this(configuration, LanguageFiles.ofEveryLanguage("voice-model.json", VoiceModel.class), downloads, taskExecutor, clock);
    }

    public VoiceModelStore(OpencookbookConfiguration configuration, Map<String, VoiceModel> modelsByLanguage,
            VerifiedDownloads downloads, TaskExecutor taskExecutor, Clock clock) {
        this.folder = Path.of(configuration.getVoiceModels().getDirectory()).toAbsolutePath().normalize();
        this.sourceUrl = configuration.getVoiceModels().getSourceUrl();
        this.modelsByLanguage = modelsByLanguage;
        this.downloads = downloads;
        this.taskExecutor = taskExecutor;
        this.update = new BackgroundUpdate(clock);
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

    public boolean isDownloadEnabled() {
        return !sourceUrl.isBlank();
    }

    public List<StoredModel> models() {
        return modelsByLanguage.entrySet().stream()
                .map(entry -> new StoredModel(entry.getKey(), entry.getValue().name(), bytesOf(archiveOf(entry.getValue()))))
                .toList();
    }

    public BackgroundUpdate.Status status() {
        return update.status();
    }

    public void downloadMissingInBackground() {
        if (isDownloadEnabled() && update.begin()) {
            taskExecutor.execute(this::downloadMissing);
        }
    }

    public synchronized void downloadMissing() {
        update.begin();
        try {
            Files.createDirectories(folder);
            var complete = true;
            for (var model : modelsByLanguage.values()) {
                complete &= Files.exists(archiveOf(model)) || download(model);
            }
            if (complete) {
                update.succeeded();
            }
        } catch (IOException e) {
            update.failed(e);
            log.warn("Could not store voice models in {}", folder, e);
        } finally {
            update.end();
        }
    }

    private static Long bytesOf(Path archive) {
        var bytes = archive.toFile().length();
        return bytes == 0 ? null : bytes;
    }

    private Path archiveOf(VoiceModel model) {
        return folder.resolve(model.name() + ".zip");
    }

    private boolean download(VoiceModel model) {
        var archive = archiveOf(model);
        var file = archive.getFileName().toString();
        try {
            downloads.file(sourceUrl + "/" + file, model.sha256(), archive, update.downloading(file));
            log.info("Downloaded voice model {}", model.name());
            return true;
        } catch (IOException e) {
            update.failed(e);
            log.warn("Could not download voice model {}, trying again later: {}", model.name(), e.toString());
            return false;
        }
    }
}
