package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.audit.AuditCredential;
import com.sterul.opencookbookapiserver.entities.audit.AuditLogEntry;
import com.sterul.opencookbookapiserver.entities.audit.AuditOutcome;
import com.sterul.opencookbookapiserver.entities.audit.AuditTarget;
import com.sterul.opencookbookapiserver.entities.recipe.IngredientEntry;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.audit.AuditLogService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class AuditLogIntegrationTest extends IntegrationTestBase {

    private static final String PASSWORD = "anna's password";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AuditLogRepository auditLog;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionTemplate transactions;

    /** One account per test, which can then be deleted whatever an earlier test left. */
    private String anna;
    private Long annaId;

    @BeforeEach
    void setUp() {
        auditLog.deleteAll();
        anna = "audit-" + UUID.randomUUID() + "@example.com";
        annaId = TestAccounts.recreate(userRepository, anna, passwordEncoder.encode(PASSWORD)).getUserId();
    }

    @Test
    void aSavedRecipeIsRecordedWithItsTargetAndHowItsIngredientsWereTyped() throws Exception {
        var recipeId = createRecipe(",\"ingredientEntry\":\"TEXT\"");

        var entry = theOnly(AuditAction.RECIPE_CREATED);
        assertThat(entry.outcome()).isEqualTo(AuditOutcome.SUCCEEDED);
        assertThat(entry.userId()).isEqualTo(annaId);
        assertThat(entry.credential()).isEqualTo(AuditCredential.SESSION);
        assertThat(entry.targetType()).isEqualTo(AuditTarget.RECIPE);
        assertThat(entry.targetId()).isEqualTo(String.valueOf(recipeId));
        assertThat(entry.details()).containsEntry("INGREDIENT_ENTRY", "TEXT");
    }

    @Test
    void theLatestEditorSaveTellsHowARecipesIngredientsWereTyped() throws Exception {
        var recipeId = createRecipe(",\"ingredientEntry\":\"TEXT\"");
        saveRecipe(recipeId, ",\"ingredientEntry\":\"FIELDS\"");
        saveRecipe(recipeId, "");

        assertThat(auditLogService.ingredientEntries(List.of(recipeId, 987654L)))
                .containsExactly(Map.entry(recipeId, IngredientEntry.FIELDS));
        assertThat(auditLogService.ingredientEntries(List.of())).isEmpty();
    }

    @Test
    void aSavedNoteIsRecordedWithoutWhatItSays() throws Exception {
        var recipeId = createRecipe("");

        mockMvc.perform(put("/api/v1/recipes/" + recipeId + "/note").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Less salt\"}"))
                .andExpect(status().isNoContent());

        var entry = theOnly(AuditAction.RECIPE_NOTE_SAVED);
        assertThat(entry.targetId()).isEqualTo(String.valueOf(recipeId));
        assertThat(entry.details()).isNullOrEmpty();
    }

    @Test
    void aRefusalNamesItsReasonAndThePathsTarget() throws Exception {
        mockMvc.perform(put("/api/v1/recipes/987654").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Not mine\"}"))
                .andExpect(status().isNotFound());

        var entry = theOnly(AuditAction.RECIPE_UPDATED);
        assertThat(entry.outcome()).isEqualTo(AuditOutcome.REFUSED);
        assertThat(entry.status()).isEqualTo(404);
        assertThat(entry.reason()).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(entry.targetId()).isEqualTo("987654");
    }

    @Test
    void aPathSegmentThatIsNoIdIsNotKeptAsTheTarget() throws Exception {
        mockMvc.perform(put("/api/v1/recipes/what-anna-typed").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Soup\"}"))
                .andExpect(status().isBadRequest());

        var entry = theOnly(AuditAction.RECIPE_UPDATED);
        assertThat(entry.status()).isEqualTo(400);
        assertThat(entry.targetId()).isNull();
    }

    @Test
    void aSyncCountsWhatItDidToItems() throws Exception {
        var list = ShoppingOps.shopMilkAndBread(mockMvc, anna);

        var entry = theOnly(AuditAction.SHOPPING_OPS_APPLIED);
        assertThat(entry.targetType()).isEqualTo(AuditTarget.SHOPPING_LIST);
        assertThat(entry.targetId()).isEqualTo(String.valueOf(list));
        assertThat(entry.details())
                .containsEntry("ITEMS_ADDED", 2)
                .containsEntry("ITEMS_ADDED_FROM_SUGGESTION", 1)
                .containsEntry("ITEMS_BOUGHT", 1)
                .doesNotContainKey("ITEMS_ADDED_FOR_MEAL");
    }

    @Test
    void anImportOfMealLinesCountsThemAsForAMeal() throws Exception {
        var list = ShoppingOps.ownList(mockMvc, anna);
        mockMvc.perform(post("/api/v1/shopping/lists/" + list + "/import").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"name\":\"Nudeln\",\"sources\":[{\"title\":\"Pasta\","
                                + "\"planDate\":\"2026-12-01\",\"mealId\":\"" + UUID.randomUUID() + "\"}]},"
                                + "{\"name\":\"Eier\",\"fromSuggestion\":true}],\"shown\":[]}"))
                .andExpect(status().isOk());

        assertThat(theOnly(AuditAction.SHOPPING_LINES_IMPORTED).details())
                .containsEntry("ITEMS_ADDED", 2)
                .containsEntry("ITEMS_ADDED_FOR_MEAL", 1)
                .containsEntry("ITEMS_ADDED_FROM_SUGGESTION", 1);
    }

    @Test
    void aSignInRecordsWhoSignedInThoughNobodyWasSignedInBefore() throws Exception {
        signIn(PASSWORD).andExpect(status().isOk());

        var entry = theOnly(AuditAction.SIGNED_IN);
        assertThat(entry.outcome()).isEqualTo(AuditOutcome.SUCCEEDED);
        assertThat(entry.userId()).isEqualTo(annaId);
        assertThat(entry.credential()).isEqualTo(AuditCredential.NONE);
    }

    @Test
    void aSignUpNamesTheAccountItCreated() throws Exception {
        TestInstance.setUp(userRepository);
        var newcomer = "audit-new-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/users/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailAddress\":\"" + newcomer + "\",\"password\":\"a-password\"}"))
                .andExpect(status().is2xxSuccessful());

        assertThat(theOnly(AuditAction.SIGNED_UP).userId())
                .isEqualTo(userRepository.findByEmailAddress(newcomer).getUserId());
    }

    @Test
    void aSignOutNamesWhoSignedOutAndARenewalIsNotRecorded() throws Exception {
        var signedIn = signIn(PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var renewed = mockMvc.perform(post("/api/v1/users/refreshToken").contentType(MediaType.APPLICATION_JSON)
                        .content(refreshTokenOf(signedIn)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/api/v1/users/logout").contentType(MediaType.APPLICATION_JSON)
                        .content(refreshTokenOf(renewed)))
                .andExpect(status().is2xxSuccessful());

        assertThat(theOnly(AuditAction.SIGNED_OUT).userId()).isEqualTo(annaId);
        assertThat(auditLog.count()).isEqualTo(2);
    }

    @Test
    void aChangeInAHouseholdNamesTheHousehold() throws Exception {
        var answer = mockMvc.perform(post("/api/v1/households").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Familie\",\"shareRecipes\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String household = JsonPath.read(answer, "$.id");

        mockMvc.perform(put("/api/v1/weekplan/2026-12-01").param("household", household).with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipes\":[{\"type\":\"SIMPLE_RECIPE\",\"title\":\"Butterbrot\"}]}"))
                .andExpect(status().isOk());

        assertThat(theOnly(AuditAction.WEEKPLAN_DAY_SAVED).householdId()).isEqualTo(household);
    }

    @Test
    void aFailedSignInKeepsNeitherTheAccountNorTheAddressTried() throws Exception {
        signIn("wrong").andExpect(status().isUnauthorized());

        var entry = theOnly(AuditAction.SIGNED_IN);
        assertThat(entry.outcome()).isEqualTo(AuditOutcome.REFUSED);
        assertThat(entry.reason()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(entry.userId()).isNull();
        assertThat(entry.details()).isEmpty();
    }

    @Test
    void readingIsNotRecorded() throws Exception {
        mockMvc.perform(get("/api/v1/recipes").with(user(anna))).andExpect(status().isOk());

        assertThat(auditLog.count()).isZero();
    }

    @Test
    void entriesOlderThanAYearAreDeleted() {
        var now = Instant.now();
        auditLog.saveAll(List.of(entryAt(now.minus(400, ChronoUnit.DAYS)), entryAt(now.minus(300, ChronoUnit.DAYS))));

        assertThat(auditLogService.deleteExpired()).isEqualTo(1);
        assertThat(auditLog.count()).isEqualTo(1);
    }

    @Test
    void anAccountsEntriesStayWithoutItOnceItIsDeleted() throws Exception {
        signIn(PASSWORD).andExpect(status().isOk());

        userRepository.deleteById(annaId);

        assertThat(theOnly(AuditAction.SIGNED_IN).userId()).isNull();
    }

    private long createRecipe(String ingredientEntry) throws Exception {
        var answer = mockMvc.perform(post("/api/v1/recipes").with(user(anna)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Soup\",\"servings\":2" + ingredientEntry + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(answer, "$.id")).longValue();
    }

    private void saveRecipe(long recipeId, String ingredientEntry) throws Exception {
        mockMvc.perform(put("/api/v1/recipes/" + recipeId).with(user(anna)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Soup\",\"servings\":2" + ingredientEntry + "}"))
                .andExpect(status().isOk());
    }

    private record Recorded(AuditOutcome outcome, int status, String reason, Long userId, String householdId,
            AuditCredential credential, AuditTarget targetType, String targetId, Map<String, Object> details) {
    }

    private Recorded theOnly(AuditAction action) {
        return transactions.execute(status -> {
            var entries = auditLog.findAll().stream().filter(entry -> entry.getAction() == action).toList();
            assertThat(entries).hasSize(1);
            var entry = entries.get(0);
            return new Recorded(entry.getOutcome(), entry.getStatus(), entry.getReason(),
                    entry.getUser() == null ? null : entry.getUser().getUserId(),
                    entry.getHousehold() == null ? null : entry.getHousehold().getId(), entry.getCredential(),
                    entry.getTargetType(), entry.getTargetId(), entry.getDetails());
        });
    }

    private static AuditLogEntry entryAt(Instant at) {
        return AuditLogEntry.builder().at(at).action(AuditAction.SIGNED_OUT).outcome(AuditOutcome.SUCCEEDED)
                .status(200).credential(AuditCredential.SESSION).build();
    }

    private static String refreshTokenOf(String tokens) {
        return "{\"refreshToken\":\"" + JsonPath.read(tokens, "$.refreshToken") + "\"}";
    }

    private ResultActions signIn(String password) throws Exception {
        return mockMvc.perform(post("/api/v1/users/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"emailAddress\":\"" + anna + "\",\"password\":\"" + password + "\"}"));
    }
}
