package com.sterul.opencookbookapiserver.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/** What apps of another API level rely on, see docs/api-compatibility.md. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
@Import(ApiCompatibilityIntegrationTest.ClientLevelProbe.class)
class ApiCompatibilityIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void aSignedInAppReadsTheLevelsThisServerServes() throws Exception {
        mockMvc.perform(get("/api/v1/instance/api-level").with(user("someone@cookpal.invalid")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.level").value(ApiLevel.newest().number()))
                .andExpect(jsonPath("$.minClientLevel").value(ApiLevel.oldest().number()));
    }

    @Test
    void anAppThatSaysNoLevelGetsTheNewest() throws Exception {
        mockMvc.perform(get(ClientLevelProbe.PATH).with(user("someone@cookpal.invalid")))
                .andExpect(status().isOk())
                .andExpect(content().string(String.valueOf(ApiLevel.newest().number())));
    }

    // An app newer than this server is served, not refused.
    @ParameterizedTest(name = "level {0}")
    @ValueSource(strings = {"1", "99"})
    void aControllerGetsTheAppsLevel(String level) throws Exception {
        mockMvc.perform(get(ClientLevelProbe.PATH).with(user("someone@cookpal.invalid")).header(ApiLevel.HEADER, level))
                .andExpect(status().isOk())
                .andExpect(content().string(level));
    }

    @Test
    void aFieldFromANewerAppIsIgnored() throws Exception {
        mockMvc.perform(post("/api/v1/users/resetPassword")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"newPassword": "a-password", "passwordResetId": "no-such-link", "addedLater": true}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_LINK_INVALID"));
    }

    @RestController
    static class ClientLevelProbe {

        static final String PATH = "/api/v1/test/client-level";

        @GetMapping(PATH)
        int clientLevel(Version client) {
            return client.getMajor();
        }
    }
}
