package com.sterul.opencookbookapiserver.services.openfoodfacts;

import java.time.LocalDate;

/**
 * The data this server has.
 *
 * @param sha256      of the file it came from
 * @param exported    the day Open Food Facts exported it
 * @param downloadUrl where everybody gets the data
 */
public record OpenFoodFactsRelease(String sha256, LocalDate exported, int products, String downloadUrl) {
}
