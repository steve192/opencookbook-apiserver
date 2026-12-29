package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.MlJobRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

/** Against a stand-in subsystem. */
@SpringBootTest(properties = {
        "opencookbook.ml.api-token=cpml_test_token",
        "opencookbook.ml.nutrition-label.jobs-per-user-per-day=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class NutritionLabelApiIntegrationTest extends IntegrationTestBase {

    private static final String KEEPER = "label-scan-keeper@example.com";
    private static final String NO_DIARY = "label-scan-without-diary@example.com";

    private static final StandInSubsystem SUBSYSTEM = new StandInSubsystem("nutrition_label", """
            {"values": {"energy_kcal": 340.0, "fat": 1.3, "saturated_fat": 0.2, "carbohydrates": 70.4, "salt": 0.05},
             "unit": "g"}""");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository users;
    @Autowired
    private FeatureReleaseRepository releases;
    @Autowired
    private MlJobRepository jobs;
    @Autowired
    private MlJobService mlJobs;

    private CookpalUser keeper;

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
        TestDiary.releaseToEverybody(releases);
        keeper = TestAccounts.ensure(users, KEEPER);
        keeper.setFoodDiary(true);
        users.save(keeper);
        TestAccounts.ensure(users, NO_DIARY);
    }

    @Test
    void theInstanceOffersIt() throws Exception {
        mockMvc.perform(get("/api/v1/instance"))
                .andExpect(jsonPath("$.nutritionLabelScanEnabled").value(true))
                .andExpect(jsonPath("$.ingredientScanEnabled").value(false));
    }

    @Test
    void aPhotographGivesTheValuesThatCouldBeRead() throws Exception {
        var started = scan(KEEPER).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(SUBSYSTEM.submitted()).contains("nutrition_label");

        mlJobs.refreshUnfinishedJobs();

        mockMvc.perform(get("/api/v1/ml/jobs/" + JsonPath.read(started, "$.id")).with(user(KEEPER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.nutritionLabel.nutrients.energyKcal").value(340.0))
                .andExpect(jsonPath("$.nutritionLabel.nutrients.saturatedFat").value(0.2))
                .andExpect(jsonPath("$.nutritionLabel.nutrients.salt").value(0.05))
                .andExpect(jsonPath("$.nutritionLabel.nutrients.protein").isEmpty())
                .andExpect(jsonPath("$.nutritionLabel.unit").value("GRAM"));
    }

    @Test
    void itHasAnAllowanceOfItsOwn() throws Exception {
        scan(KEEPER).andExpect(status().isOk());
        mlJobs.submitIngredientScan(keeper, photograph());
        scan(KEEPER).andExpect(status().isOk());

        scan(KEEPER).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("SCAN_DAILY_LIMIT_REACHED"));
    }

    @Test
    void anAdministratorSeesBothAllowancesAndGivesThemBack() throws Exception {
        scan(KEEPER);
        scan(KEEPER);
        mlJobs.submitIngredientScan(keeper, photograph());

        mockMvc.perform(get("/api/v1/admin/ml/quota").with(TestAccounts.operator("operator@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyLimits.NUTRITION_LABELS").value(2))
                .andExpect(jsonPath("$.dailyLimits.SCANS").value(20))
                .andExpect(jsonPath("$.users[0].emailAddress").value(KEEPER))
                .andExpect(jsonPath("$.users[0].used.NUTRITION_LABELS").value(2))
                .andExpect(jsonPath("$.users[0].used.SCANS").value(1));

        mockMvc.perform(post("/api/v1/admin/ml/quota/" + keeper.getUserId() + "/reset")
                        .with(TestAccounts.operator("operator@example.com")))
                .andExpect(jsonPath("$.users").isEmpty());
        scan(KEEPER).andExpect(status().isOk());
    }

    @Test
    void itIsOnlyForPeopleWhoKeepADiary() throws Exception {
        scan(NO_DIARY).andExpect(status().isForbidden());

        assertThat(jobs.count()).isZero();
    }

    private ResultActions scan(String person) throws Exception {
        return mockMvc.perform(multipart("/api/v1/ml/nutrition-label").file(photograph()).with(user(person)));
    }

    private static MockMultipartFile photograph() {
        return new MockMultipartFile("image", "package.jpg", "image/jpeg",
                "not-really-a-jpeg".getBytes(StandardCharsets.UTF_8));
    }
}
