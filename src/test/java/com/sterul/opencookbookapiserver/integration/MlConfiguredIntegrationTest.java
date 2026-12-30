package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.sterul.opencookbookapiserver.entities.ml.MlErasedAccount;
import com.sterul.opencookbookapiserver.repositories.MlErasedAccountRepository;
import com.sterul.opencookbookapiserver.services.UserService;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/**
 * An instance that has a subsystem configured, pointed at one that is not there.
 *
 * Nothing here needs a real subsystem: the point is that the endpoints exist, that requests
 * reach them, and that a subsystem which cannot be reached reads as the feature being
 * unavailable rather than as every scan being a mysterious error.
 */
@SpringBootTest(properties = {
        // Port 1 is reliably closed, so every call fails at connect.
        "opencookbook.ml.service-url=http://127.0.0.1:1",
        "opencookbook.ml.api-token=cpml_test_token",
        "opencookbook.ml.connect-timeout-seconds=1",
        "opencookbook.ml.request-timeout-seconds=1",
        // Donated scans only outlive an account whose address a mail reaches.
        "opencookbook.smtpHost=smtp.cookpal.invalid",
        "opencookbook.instanceURL=https://cookpal.invalid",
        "opencookbook.mail-from=cookpal@cookpal.invalid",
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class MlConfiguredIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private MlErasedAccountRepository erasedAccounts;

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/ml/nutrition-label", "/api/v1/ml/package-front"})
    @WithMockUser("test@test.com")
    void packagesAreOnlyScannedWhereThatIsTurnedOn(String path) throws Exception {
        mockMvc.perform(multipart(path).file(photograph()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser("test@test.com")
    void theScanEndpointExistsAndAcceptsPhotographs() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        // The subsystem is unreachable, so this is the "unavailable" answer rather than a 404.
        mockMvc.perform(multipart("/api/v1/ml/recipe-ocr").file(photograph()))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    @WithMockUser("test@test.com")
    void aScanWithNoPhotographIsRefusedBeforeAnythingIsSent() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        mockMvc.perform(multipart("/api/v1/ml/recipe-ocr"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser("test@test.com")
    void aCropInPixelsInsteadOfFractionsIsRefusedHere() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        mockMvc.perform(multipart("/api/v1/ml/recipe-ocr")
                .file(photograph())
                .param("payload", "{\"pages\":[{\"crop\":[[900,10],[1,0],[1,1],[0,1]]}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser("test@test.com")
    void oneUsersJobCannotBeFoundByAnother() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        mockMvc.perform(get("/api/v1/ml/jobs/does-not-exist"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser("test@test.com")
    void onlyAnOwnRecipeCanBeReportedForAScan() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        mockMvc.perform(post("/api/v1/ml/jobs/any/outcome")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"recipeId\": 987654321}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/ml/jobs/any/outcome")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser("leaving-ml@cookpal.invalid")
    void anAccountDeletedByItsOwnerTakesItsDonatedScansAlong() throws Exception {
        var leaving = userService.createUser("leaving-ml@cookpal.invalid", "a-password", true, null);

        mockMvc.perform(delete("/api/v1/users/self")).andExpect(status().isOk());

        assertThat(erasedAccounts.findById(leaving.getUserId())).get()
                .extracting(MlErasedAccount::getEmailAddress).isNull();
    }

    @Test
    @WithMockUser("donor-ml@cookpal.invalid")
    void donatedScansStayWhenTheirOwnerSaysSo() throws Exception {
        var donor = userService.createUser("donor-ml@cookpal.invalid", "a-password", true, null);

        mockMvc.perform(delete("/api/v1/users/self?keepDonatedScans=true")).andExpect(status().isOk());

        assertThat(erasedAccounts.findById(donor.getUserId())).get()
                .extracting(MlErasedAccount::getEmailAddress).isEqualTo("donor-ml@cookpal.invalid");
    }

    @Test
    void donatedScansStayWhenAnUnusedAccountIsDeleted() {
        var forgotten = userService.createUser("forgotten-ml@cookpal.invalid", "a-password", true, null);

        userService.deleteInactiveUser(forgotten);

        assertThat(erasedAccounts.findById(forgotten.getUserId())).get()
                .extracting(MlErasedAccount::getEmailAddress).isEqualTo("forgotten-ml@cookpal.invalid");
    }

    @Test
    @WithMockUser("test@test.com")
    void nothingIsOfferedToBeKeptWhileTheSubsystemDoesNotAnswer() throws Exception {
        TestUtils.whenAuthenticated(userRepository);

        mockMvc.perform(get("/api/v1/ml/training-data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canOutliveAccount").value(false));
    }

    @Test
    void anUnreachableSubsystemMeansTheFeatureIsReportedUnavailable() throws Exception {
        mockMvc.perform(get("/api/v1/instance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ocrImportEnabled").value(false))
                .andExpect(jsonPath("$.ingredientScanEnabled").value(false))
                .andExpect(jsonPath("$.nutritionLabelScanEnabled").value(false))
                .andExpect(jsonPath("$.packageFrontScanEnabled").value(false));
    }

    @Test
    void anOperatorCanSeeThisInstancesUsage() throws Exception {
        mockMvc.perform(get("/api/v1/admin/ml").with(TestAccounts.operator("operator@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalJobs").exists())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void anOperatorCanSeeWhoHasUsedTodaysScanAllowance() throws Exception {
        mockMvc.perform(get("/api/v1/admin/ml/quota").with(TestAccounts.operator("operator@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimits.SCANS").exists())
                .andExpect(jsonPath("$.users").isArray());
    }

    @Test
    @WithMockUser(username = "someone@example.com")
    void theQuotaViewIsNotForOrdinaryUsers() throws Exception {
        mockMvc.perform(get("/api/v1/admin/ml/quota"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "someone@example.com")
    void norIsResettingSomebodysAllowance() throws Exception {
        mockMvc.perform(post("/api/v1/admin/ml/quota/1/reset"))
                .andExpect(status().isForbidden());
    }

    private MockMultipartFile photograph() {
        return new MockMultipartFile(
                "images", "page.jpg", "image/jpeg", "not-really-a-jpeg".getBytes());
    }
}
