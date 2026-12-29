package com.sterul.opencookbookapiserver.controllers.responses;

import java.time.LocalDate;

import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsRelease;

/**
 * Which data of Open Food Facts this server uses.
 *
 * @param downloadUrl where everybody gets the data, as its licence asks for
 */
public record OpenFoodFactsInfo(LocalDate exported, int products, String downloadUrl) {

    public static OpenFoodFactsInfo of(OpenFoodFactsRelease release) {
        return new OpenFoodFactsInfo(release.exported(), release.products(), release.downloadUrl());
    }
}
