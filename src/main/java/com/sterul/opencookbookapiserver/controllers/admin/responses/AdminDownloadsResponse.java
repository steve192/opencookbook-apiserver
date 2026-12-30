package com.sterul.opencookbookapiserver.controllers.admin.responses;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.sterul.opencookbookapiserver.services.BackgroundUpdate;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsRelease;
import com.sterul.opencookbookapiserver.services.voice.VoiceModelStore;

public record AdminDownloadsResponse(OpenFoodFacts openFoodFacts, VoiceModels voiceModels) {

    /** @param exported the day of the data in use; null, like the count, while there is none */
    public record OpenFoodFacts(boolean enabled, LocalDate exported, Integer products, BackgroundUpdate.Status update) {

        public static OpenFoodFacts of(boolean enabled, Optional<OpenFoodFactsRelease> release, BackgroundUpdate.Status update) {
            return new OpenFoodFacts(enabled, release.map(OpenFoodFactsRelease::exported).orElse(null),
                    release.map(OpenFoodFactsRelease::products).orElse(null), update);
        }
    }

    /** @param enabled whether this server downloads the missing ones */
    public record VoiceModels(boolean enabled, List<VoiceModelStore.StoredModel> models, BackgroundUpdate.Status update) {
    }
}
