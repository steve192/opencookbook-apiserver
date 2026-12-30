package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminDownloadsResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsService;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsUpdater;
import com.sterul.opencookbookapiserver.services.voice.VoiceModelStore;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(AdminPaths.BASE + "/downloads")
@Tag(name = "Downloads", description = "Data this server gets from elsewhere, and how far it is with it")
public class AdminDownloadController {

    private final OpenFoodFactsService openFoodFacts;
    private final OpenFoodFactsUpdater openFoodFactsUpdater;
    private final VoiceModelStore voiceModels;

    public AdminDownloadController(OpenFoodFactsService openFoodFacts, OpenFoodFactsUpdater openFoodFactsUpdater,
            VoiceModelStore voiceModels) {
        this.openFoodFacts = openFoodFacts;
        this.openFoodFactsUpdater = openFoodFactsUpdater;
        this.voiceModels = voiceModels;
    }

    @Operation(summary = "What this server has, and what it is downloading now")
    @GetMapping
    public AdminDownloadsResponse getDownloads() {
        return new AdminDownloadsResponse(
                AdminDownloadsResponse.OpenFoodFacts.of(openFoodFacts.isEnabled(), openFoodFacts.release(), openFoodFactsUpdater.status()),
                new AdminDownloadsResponse.VoiceModels(voiceModels.isDownloadEnabled(), voiceModels.models(), voiceModels.status()));
    }

    @Operation(summary = "Look for newer data of Open Food Facts now",
            description = "Loads it in the background, also when it failed lately; GET tells how far it is. "
                    + "Does nothing while an update is running.")
    @Audited(AuditAction.ADMIN_OPEN_FOOD_FACTS_UPDATE_STARTED)
    @PostMapping("/open-food-facts")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void updateOpenFoodFacts() {
        openFoodFactsUpdater.retryInBackground();
    }

    @Operation(summary = "Download the missing voice models now",
            description = "Done in the background; GET tells how far it is. Does nothing while a download is running.")
    @Audited(AuditAction.ADMIN_VOICE_MODEL_DOWNLOAD_STARTED)
    @PostMapping("/voice-models")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void downloadVoiceModels() {
        voiceModels.downloadMissingInBackground();
    }
}
