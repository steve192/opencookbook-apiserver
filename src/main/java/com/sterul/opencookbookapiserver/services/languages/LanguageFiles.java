package com.sterul.opencookbookapiserver.services.languages;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.SortedMap;
import java.util.TreeMap;

import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import tools.jackson.databind.json.JsonMapper;

/** Reads what the server knows about its languages, from {@code languages/xx/}. */
public final class LanguageFiles {

    private LanguageFiles() {
    }

    /**
     * @param file the file's name, the same in every language's folder
     * @param type what each file holds
     * @return the contents by language code
     */
    public static <T> SortedMap<String, T> ofEveryLanguage(String file, Class<T> type) {
        var json = JsonMapper.builder().build();
        var contents = new TreeMap<String, T>();
        try {
            for (var resource : new PathMatchingResourcePatternResolver().getResources("classpath*:languages/*/" + file)) {
                var folders = resource.getURL().getPath().split("/");
                try (var stream = resource.getInputStream()) {
                    contents.put(folders[folders.length - 2], json.readValue(stream, type));
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("The languages' " + file + " cannot be read", exception);
        }
        return contents;
    }
}
