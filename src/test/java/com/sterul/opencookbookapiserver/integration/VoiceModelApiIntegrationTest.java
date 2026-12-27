package com.sterul.opencookbookapiserver.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Handing the voice models to signed-in apps. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class VoiceModelApiIntegrationTest extends IntegrationTestBase {

    private static final String GERMAN = "/api/v1/voice-models/de";
    private static final String FRENCH = "/api/v1/voice-models/fr";

    @TempDir
    private static Path folder;

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void voiceModels(DynamicPropertyRegistry registry) {
        registry.add("opencookbook.voice-models.directory", folder::toString);
    }

    @Test
    void signedInAppsGetTheModel() throws Exception {
        storeGerman();

        mockMvc.perform(get(GERMAN).with(user("cook@example.com")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(content().string("model"));
    }

    @Test
    void nobodyElseDoes() throws Exception {
        storeGerman();

        mockMvc.perform(get(GERMAN)).andExpect(status().isUnauthorized());
    }

    @Test
    void aModelNotDownloadedYetIsUnavailableAndAnUnknownOneNotFound() throws Exception {
        mockMvc.perform(get(FRENCH).with(user("cook@example.com")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("TEMPORARILY_UNAVAILABLE"));
        mockMvc.perform(get("/api/v1/voice-models/xx").with(user("cook@example.com")))
                .andExpect(status().isNotFound());
    }

    private static void storeGerman() throws IOException {
        Files.writeString(folder.resolve("vosk-model-small-de-0.15.zip"), "model");
    }
}
