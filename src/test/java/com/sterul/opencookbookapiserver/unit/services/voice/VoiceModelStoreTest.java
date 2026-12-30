package com.sterul.opencookbookapiserver.unit.services.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.core.task.SyncTaskExecutor;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.services.VerifiedDownloads;
import com.sterul.opencookbookapiserver.services.voice.VoiceModel;
import com.sterul.opencookbookapiserver.services.voice.VoiceModelStore;
import com.sun.net.httpserver.HttpServer;

class VoiceModelStoreTest {

    /** What "hello" hashes to. */
    private static final String HELLO_SHA256 = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";
    private static final VoiceModel GERMAN = new VoiceModel("model-de", HELLO_SHA256);
    private static final VoiceModel ENGLISH = new VoiceModel("model-en", HELLO_SHA256);

    @TempDir
    private Path folder;

    private final Map<String, String> offered = new ConcurrentHashMap<>();
    private final AtomicInteger requests = new AtomicInteger();
    private HttpServer source;
    private VoiceModelStore store;

    @BeforeEach
    void startSource() throws IOException {
        source = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        source.createContext("/", exchange -> {
            requests.incrementAndGet();
            var content = offered.get(exchange.getRequestURI().getPath());
            if (content == null) {
                exchange.sendResponseHeaders(503, -1);
            } else {
                var bytes = content.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        source.start();
        var configuration = new OpencookbookConfiguration();
        configuration.getVoiceModels().setDirectory(folder.resolve("voice-models").toString());
        configuration.getVoiceModels().setSourceUrl("http://localhost:" + source.getAddress().getPort());
        store = new VoiceModelStore(configuration, new TreeMap<>(Map.of("de", GERMAN, "en", ENGLISH)), new VerifiedDownloads(),
                new SyncTaskExecutor(), Clock.systemUTC());
    }

    @AfterEach
    void stopSource() {
        source.stop(0);
    }

    @Test
    void downloadsEachModelOnce() throws IOException {
        offered.putAll(Map.of("/model-de.zip", "hello", "/model-en.zip", "hello"));

        store.downloadMissing();
        store.downloadMissing();

        assertEquals("hello", Files.readString(store.archive("de")));
        assertEquals("hello", Files.readString(store.archive("en")));
        assertEquals(2, requests.get());
    }

    @Test
    void oneFailedDownloadStopsNoOtherAndIsTriedAgain() throws IOException {
        offered.put("/model-en.zip", "hello");
        store.downloadMissing();

        assertUnavailable("de");
        assertEquals("hello", Files.readString(store.archive("en")));

        offered.put("/model-de.zip", "hello");
        store.downloadMissing();
        assertEquals("hello", Files.readString(store.archive("de")));
    }

    @Test
    void keepsNothingWithAnotherChecksum() throws IOException {
        offered.putAll(Map.of("/model-de.zip", "something else", "/model-en.zip", "something else"));

        store.downloadMissing();

        assertUnavailable("de");
        try (var files = Files.list(folder.resolve("voice-models"))) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void saysWhatItHasAndWhatWentWrong() {
        offered.put("/model-en.zip", "hello");
        store.downloadMissingInBackground();

        assertEquals(List.of(new VoiceModelStore.StoredModel("de", "model-de", null),
                new VoiceModelStore.StoredModel("en", "model-en", 5L)), store.models());
        assertEquals("Answered with status 503", store.status().lastCheck().failure());
        assertNull(store.status().running());

        offered.put("/model-de.zip", "hello");
        store.downloadMissingInBackground();
        assertNull(store.status().lastCheck().failure());
    }

    @Test
    void knowsOnlyTheModelsOfItsLanguages() {
        assertThrows(ElementNotFound.class, () -> store.archive("../application"));
    }

    private void assertUnavailable(String language) {
        var failure = assertThrows(ApiException.class, () -> store.archive(language));
        assertEquals(ApiErrorCode.TEMPORARILY_UNAVAILABLE, failure.getErrorCode());
    }
}
