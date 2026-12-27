package com.sterul.opencookbookapiserver.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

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
        var recipeId = createSoup();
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
    void collectionsAreListedAndCounted() throws Exception {
        var household = TestHouseholds.start(mockMvc, cook.getEmailAddress(), "Home");
        TestHouseholds.share(mockMvc, household, cook.getEmailAddress());
        var winter = createCollection("Winter", true, "null", "");
        createCollection("Empty", false, "null", '"' + household + '"');
        createCollection("Quick", false, "{\"maxMinutes\":30,\"ingredients\":[\"Leek\"],\"collectionIds\":[],"
                + "\"favourite\":false,\"longNotCooked\":false,\"inEveryCollection\":false}", "");
        var created = lastChangeOf(winter);
        mockMvc.perform(post("/api/v1/recipe-collections/" + winter + "/recipes").with(user(cook.getEmailAddress()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"added\":[" + createSoup() + "],\"removed\":[]}"))
                .andExpect(status().isNoContent());

        assertNotEquals(created, lastChangeOf(winter));
        mockMvc.perform(get("/api/v1/admin/recipe-collections").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title").value(contains("Winter", "Empty", "Quick")))
                .andExpect(jsonPath("$[*].recipes").value(contains(1, 0, null)))
                .andExpect(jsonPath("$[*].automatic").value(contains(false, false, true)))
                .andExpect(jsonPath("$[*].onStartPage").value(contains(true, false, false)))
                .andExpect(jsonPath("$[*].hiddenInAHousehold").value(contains(false, true, false)))
                .andExpect(jsonPath("$[*].filters[*]").value(contains("TIME", "INGREDIENTS")));
        mockMvc.perform(get("/api/v1/admin/recipe-collections/statistics").with(operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filledByHand").value(2))
                .andExpect(jsonPath("$.automatic").value(1))
                .andExpect(jsonPath("$.people").value(1))
                .andExpect(jsonPath("$.recipesInCollections").value(1))
                .andExpect(jsonPath("$.empty").value(1))
                .andExpect(jsonPath("$.onStartPage").value(1))
                .andExpect(jsonPath("$.hiddenInAHousehold").value(1))
                .andExpect(jsonPath("$.filters[?(@.count == 1)].key").value(contains("TIME", "INGREDIENTS")))
                .andExpect(jsonPath("$.peopleChanging").value(1))
                .andExpect(jsonPath("$.created").value(3))
                .andExpect(jsonPath("$.recipeChanges").value(1))
                .andExpect(jsonPath("$.settingsChanges").value(0))
                .andExpect(jsonPath("$.deleted").value(0));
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
                "/weekplans/statistics", "/imports/statistics", "/recipe-collections",
                "/recipe-collections/statistics")) {
            mockMvc.perform(get("/api/v1/admin" + path).with(user(cook.getEmailAddress())))
                    .andExpect(status().isForbidden());
        }
    }

    private Integer createSoup() throws Exception {
        return create("/api/v1/recipes", "{\"title\":\"Soup\",\"servings\":2}", status().isOk());
    }

    private Integer createCollection(String title, boolean onStartPage, String rule, String hiddenIn)
            throws Exception {
        return create("/api/v1/recipe-collections",
                "{\"title\":\"%s\",\"onStartPage\":%s,\"rule\":%s,\"hiddenInHouseholdIds\":[%s]}"
                        .formatted(title, onStartPage, rule, hiddenIn), status().isCreated());
    }

    private String lastChangeOf(Integer collection) throws Exception {
        var answer = mockMvc.perform(get("/api/v1/admin/recipe-collections").with(operator()))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<List<String>>read(answer, "$[?(@.id == " + collection + ")].lastChange").getFirst();
    }

    private Integer create(String path, String content, ResultMatcher succeeded) throws Exception {
        var answer = mockMvc.perform(post(path).with(user(cook.getEmailAddress()))
                        .contentType(MediaType.APPLICATION_JSON).content(content))
                .andExpect(succeeded).andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.id");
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
