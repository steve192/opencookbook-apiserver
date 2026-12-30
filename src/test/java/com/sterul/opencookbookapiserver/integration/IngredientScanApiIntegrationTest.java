package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.repositories.MlJobRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

/** Against a stand-in subsystem, on an instance that reads ingredients but no recipes. */
@SpringBootTest(properties = {
        "opencookbook.ml.api-token=cpml_test_token",
        "opencookbook.ml.recipe-ocr.enabled=false",
        "opencookbook.ml.jobs-per-user-per-day=1"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class IngredientScanApiIntegrationTest extends IntegrationTestBase {

    private static final String COOK = "ingredient-scan-cook@example.com";
    private static final String SOMEBODY_ELSE = "ingredient-scan-other@example.com";

    private static final StandInSubsystem SUBSYSTEM = new StandInSubsystem(Map.of("ingredient_scan",
            "{\"ingredients\": [\"eggs\", \"a thing nobody owns\"]}"));

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository users;
    @Autowired
    private IngredientRepository ingredients;
    @Autowired
    private MlJobRepository jobs;
    @Autowired
    private MlJobService mlJobs;

    @DynamicPropertySource
    static void pointAtTheStandIn(DynamicPropertyRegistry registry) {
        registry.add("opencookbook.ml.service-url", SUBSYSTEM::url);
    }

    @AfterAll
    static void stopTheStandIn() {
        SUBSYSTEM.stop();
    }

    @BeforeEach
    void setUp() {
        jobs.deleteAll();
        ingredients.deleteAll();
        var cook = TestAccounts.ensure(users, COOK);
        TestAccounts.ensure(users, SOMEBODY_ELSE);
        var eggs = new Ingredient();
        eggs.setName("Eggs");
        eggs.setOwner(cook);
        ingredients.save(eggs);
    }

    @Test
    void theInstanceOffersIngredientScansWithoutRecipeScans() throws Exception {
        mockMvc.perform(get("/api/v1/instance"))
                .andExpect(jsonPath("$.ingredientScanEnabled").value(true))
                .andExpect(jsonPath("$.ocrImportEnabled").value(false));
    }

    @Test
    void aPhotographNamesTheCooksOwnIngredients() throws Exception {
        var job = startScan();
        assertThat(SUBSYSTEM.submitted()).contains("ingredient_scan");

        mlJobs.refreshUnfinishedJobs();

        mockMvc.perform(get("/api/v1/ml/jobs/" + job).with(user(COOK)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.ingredients.length()").value(1))
                .andExpect(jsonPath("$.ingredients[0].id").isNumber())
                .andExpect(jsonPath("$.ingredients[0].name").value("Eggs"))
                .andExpect(jsonPath("$.recipe").isEmpty());
    }

    @Test
    void aScanBelongsToWhoeverStartedIt() throws Exception {
        var job = startScan();

        mockMvc.perform(get("/api/v1/ml/jobs/" + job).with(user(SOMEBODY_ELSE))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/ml/jobs/" + job).with(user(SOMEBODY_ELSE))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/ml/jobs/" + job).with(user(COOK))).andExpect(status().isOk());
    }

    @Test
    void ingredientScansUseUpTheDailyAllowance() throws Exception {
        startScan();

        mockMvc.perform(multipart("/api/v1/ml/ingredient-scan").file(photograph()).with(user(COOK)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("SCAN_DAILY_LIMIT_REACHED"));
    }

    @Test
    void aRequestWithoutAPhotographIsRefused() throws Exception {
        mockMvc.perform(multipart("/api/v1/ml/ingredient-scan").with(user(COOK))).andExpect(status().isBadRequest());
    }

    private String startScan() throws Exception {
        var started = mockMvc.perform(multipart("/api/v1/ml/ingredient-scan").file(photograph()).with(user(COOK)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(started, "$.id");
    }

    private static MockMultipartFile photograph() {
        return new MockMultipartFile("image", "fridge.jpg", "image/jpeg",
                "not-really-a-jpeg".getBytes(StandardCharsets.UTF_8));
    }
}
