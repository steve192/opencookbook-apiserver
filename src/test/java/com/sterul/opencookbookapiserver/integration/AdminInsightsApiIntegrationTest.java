package com.sterul.opencookbookapiserver.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/** Other test classes share the database, so rows are found by this test's account and counts come from the log. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class AdminInsightsApiIntegrationTest extends IntegrationTestBase {

    private static final String OPERATOR = "insights-operator@example.com";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AuditLogRepository auditLog;
    @Autowired
    private UserRepository userRepository;

    private CookpalUser cook;

    @BeforeEach
    void setUp() {
        auditLog.deleteAll();
        cook = TestAccounts.recreate(userRepository, "insights-" + UUID.randomUUID() + "@example.com", "unused");
    }

    @Test
    void aListShowsWhatIsOnItAndWhoChangedIt() throws Exception {
        var list = ShoppingOps.shopMilkAndBread(mockMvc, cook.getEmailAddress());

        var mine = "$[?(@.scope.emailAddress == '" + cook.getEmailAddress() + "')]";
        mockMvc.perform(get("/api/v1/admin/shopping/lists").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(mine + ".id").value(contains((int) list)))
                .andExpect(jsonPath(mine + ".itemsOnList").value(contains(1)))
                .andExpect(jsonPath(mine + ".boughtRecently").value(contains(1)))
                .andExpect(jsonPath(mine + ".peopleChanging").value(contains(1)));
        mockMvc.perform(get("/api/v1/admin/shopping/regulars").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(mine + ".name").value(contains("Milch")))
                .andExpect(jsonPath(mine + ".state").value(contains("NO_RHYTHM")));
    }

    @Test
    void theShoppingStatisticsCountAdditionsByOrigin() throws Exception {
        ShoppingOps.shopMilkAndBread(mockMvc, cook.getEmailAddress());

        mockMvc.perform(get("/api/v1/admin/shopping/statistics").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listsChanged").value(1))
                .andExpect(jsonPath("$.peopleChangingLists").value(1))
                .andExpect(jsonPath("$.addedTyped").value(1))
                .andExpect(jsonPath("$.addedFromSuggestion").value(1))
                .andExpect(jsonPath("$.addedForMeal").value(0))
                .andExpect(jsonPath("$.itemsBought").value(1));
    }

    @Test
    void aPlanCountsItsMealsByKind() throws Exception {
        var answer = mockMvc.perform(post("/api/v1/recipes").with(user(cook.getEmailAddress()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Soup\",\"servings\":2}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Integer recipeId = JsonPath.read(answer, "$.id");
        var day = LocalDate.now().plusDays(3).toString();
        mockMvc.perform(put("/api/v1/weekplan/" + day).with(user(cook.getEmailAddress()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipes\":[{\"type\":\"NORMAL_RECIPE\",\"recipeId\":" + recipeId + "},"
                                + "{\"type\":\"SIMPLE_RECIPE\",\"title\":\"Pizzaabend\"}]}"))
                .andExpect(status().isOk());

        var mine = "$[?(@.scope.userId == " + cook.getUserId() + ")]";
        mockMvc.perform(get("/api/v1/admin/weekplans").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath(mine + ".plannedDays").value(contains(1)))
                .andExpect(jsonPath(mine + ".recipeMeals").value(contains(1)))
                .andExpect(jsonPath(mine + ".quickMeals").value(contains(1)))
                .andExpect(jsonPath(mine + ".leftoverMeals").value(contains(0)))
                .andExpect(jsonPath(mine + ".lastDate").value(contains(day)));
        mockMvc.perform(get("/api/v1/admin/weekplans/statistics").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peoplePlanning").value(1))
                .andExpect(jsonPath("$.daySaves").value(1));
    }

    @Test
    void theImportStatisticsTellOutcomesInputsAndHostsApart() throws Exception {
        var now = Instant.now();
        auditLog.saveAll(List.of(
                imported(now, AuditOutcome.SUCCEEDED, null,
                        Map.of("INPUT", "LINK", "HOST", "good.example", "SAVED", true)),
                imported(now, AuditOutcome.SUCCEEDED, null,
                        Map.of("INPUT", "LINK", "HOST", "good.example", "SAVED", false)),
                imported(now, AuditOutcome.REFUSED, "IMPORT_NOT_SUPPORTED",
                        Map.of("INPUT", "LINK", "HOST", "bad.example")),
                imported(now, AuditOutcome.FAILED, "INTERNAL_ERROR", Map.of("INPUT", "TEXT")),
                imported(now.minus(40, ChronoUnit.DAYS), AuditOutcome.FAILED, "INTERNAL_ERROR",
                        Map.of("INPUT", "TEXT"))));

        mockMvc.perform(get("/api/v1/admin/imports/statistics").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptsByOutcome.SUCCEEDED").value(2))
                .andExpect(jsonPath("$.attemptsByOutcome.REFUSED").value(1))
                .andExpect(jsonPath("$.attemptsByOutcome.FAILED").value(1))
                .andExpect(jsonPath("$.saved").value(1))
                .andExpect(jsonPath("$.drafts").value(1))
                .andExpect(jsonPath("$.inputs[0].key").value("LINK"))
                .andExpect(jsonPath("$.inputs[0].count").value(3))
                .andExpect(jsonPath("$.peopleImporting").value(1))
                .andExpect(jsonPath("$.unsuccessfulHosts[*].key").value(contains("bad.example")))
                .andExpect(jsonPath("$.reasons[*].key").value(hasItem("IMPORT_NOT_SUPPORTED")))
                .andExpect(jsonPath("$.scansByStatus").doesNotExist());
    }

    @Test
    void theInstanceTellsTheLiveConnectionsAndTheirLimit() throws Exception {
        mockMvc.perform(get("/api/v1/admin/instance").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liveUpdates.enabled").value(true))
                .andExpect(jsonPath("$.liveUpdates.connections").value(0))
                .andExpect(jsonPath("$.liveUpdates.maxConnections").value(8192));
    }

    @Test
    void anOrdinaryUserCannotReadTheInsights() throws Exception {
        for (var path : List.of("/shopping/lists", "/shopping/regulars", "/shopping/statistics", "/weekplans",
                "/weekplans/statistics", "/imports/statistics")) {
            mockMvc.perform(get("/api/v1/admin" + path).with(user(cook.getEmailAddress())))
                    .andExpect(status().isForbidden());
        }
    }

    private AuditLogEntry imported(Instant at, AuditOutcome outcome, String reason, Map<String, Object> details) {
        return AuditLogEntry.builder().at(at).user(cook).action(AuditAction.RECIPE_IMPORTED).outcome(outcome)
                .status(outcome == AuditOutcome.SUCCEEDED ? 200 : 400).reason(reason)
                .credential(AuditCredential.SESSION).details(details).build();
    }

    private static RequestPostProcessor operator() {
        return TestAccounts.operator(OPERATOR);
    }
}
