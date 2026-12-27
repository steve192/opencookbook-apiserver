package com.sterul.opencookbookapiserver.cronjobs;

import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.sterul.opencookbookapiserver.configurations.ConditionalOnPropertyNotBlank;
import com.sterul.opencookbookapiserver.services.voice.VoiceModelStore;

/** Downloads the voice models on start, and every hour those it could not get. */
@EnableScheduling
@Configuration
@ConditionalOnPropertyNotBlank("opencookbook.voice-models.source-url")
public class VoiceModelDownloadJob {

    private final VoiceModelStore voiceModels;
    private final TaskExecutor taskExecutor;

    public VoiceModelDownloadJob(VoiceModelStore voiceModels,
            @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.voiceModels = voiceModels;
        this.taskExecutor = taskExecutor;
    }

    /** Not in the job itself: a slow download would hold up the other jobs and restoring a backup. */
    @Scheduled(initialDelay = 0, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void downloadMissing() {
        taskExecutor.execute(voiceModels::downloadMissing);
    }
}
