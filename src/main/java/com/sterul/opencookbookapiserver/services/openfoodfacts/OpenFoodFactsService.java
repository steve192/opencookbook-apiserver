package com.sterul.opencookbookapiserver.services.openfoodfacts;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.languages.LanguageFiles;

/** Products from Open Food Facts, for people to choose beside our own. Knows nothing while turned off. */
@Service
public class OpenFoodFactsService {

    private final OpenFoodFactsStore store;
    private final OpencookbookConfiguration.OpenFoodFacts configuration;
    /** By language, where people who speak it buy their food. */
    private final Map<String, String[]> countries = LanguageFiles.ofEveryLanguage("product-countries.json", String[].class);

    public OpenFoodFactsService(OpenFoodFactsStore store, OpencookbookConfiguration configuration) {
        this.store = store;
        this.configuration = configuration.getOpenFoodFacts();
    }

    public boolean isEnabled() {
        return configuration.isEnabled();
    }

    /** Empty also until the first download is through. */
    public Optional<OpenFoodFactsRelease> release() {
        return isEnabled() ? store.release() : Optional.empty();
    }

    public Optional<OpenFoodFactsProduct> find(String barcode) {
        return isEnabled() ? store.find(barcode) : Optional.empty();
    }

    /** What is sold where people speak the language comes first, and of that the most scanned. */
    public List<OpenFoodFactsProduct> search(String text, String language, int limit) {
        return isEnabled() ? store.search(text, countries.getOrDefault(language, new String[0]), limit) : List.of();
    }
}
