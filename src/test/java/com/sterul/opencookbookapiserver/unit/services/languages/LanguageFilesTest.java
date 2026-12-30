package com.sterul.opencookbookapiserver.unit.services.languages;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.unit.services.catalogue.ShippedCatalogueDataset;

import tools.jackson.databind.json.JsonMapper;

/** Adding a server language adds its files; the catalogue's languages say which there are. */
class LanguageFilesTest {

    private static final Path LANGUAGES = Path.of("src", "main", "resources", "languages");
    private static final Set<String> FILES = Set.of("text-analysis.json", "recipe-text.json", "voice-model.json",
            "product-countries.json");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void everyCatalogueLanguageHasItsFilesAndNoOtherLanguageHasAny() throws IOException {
        var catalogue = new TreeSet<>(ShippedCatalogueDataset.READER.manifest().languages());
        try (var folders = Files.list(LANGUAGES)) {
            assertEquals(catalogue, folders.map(folder -> folder.getFileName().toString()).collect(Collectors.toCollection(TreeSet::new)));
        }
        for (var language : catalogue) {
            for (var file : FILES) {
                assertTrue(Files.isRegularFile(LANGUAGES.resolve(language).resolve(file)), language + " has no " + file);
            }
        }
    }

    @Test
    void everyLanguageNamesTheSameKindsOfRecipeTextWords() throws IOException {
        var english = kindsOf("en");
        for (var language : ShippedCatalogueDataset.READER.manifest().languages()) {
            assertEquals(english, kindsOf(language), language + " recipe-text.json");
        }
    }

    private static Set<String> kindsOf(String language) throws IOException {
        var words = JSON.readTree(Files.readString(LANGUAGES.resolve(language).resolve("recipe-text.json")));
        return words.propertyNames().stream().collect(Collectors.toCollection(TreeSet::new));
    }
}
