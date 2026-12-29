package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestAccounts.operator;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/** Who has a feature that is still being tried out, and that nobody else notices it. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class FeatureApiIntegrationTest extends IntegrationTestBase {

    private static final String FEATURE = "/api/v1/admin/features/FOOD_DIARY";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private FeatureReleaseRepository releases;

    private CookpalUser anna;
    private RequestPostProcessor admin;

    @BeforeEach
    void setUp() {
        releases.deleteAll();
        anna = TestAccounts.ensure(userRepository, "anna-" + UUID.randomUUID() + "@example.com");
        admin = operator(TestInstance.setUp(userRepository).getEmailAddress());
    }

    @Test
    void anInstanceSeesNothingOfAFeatureNobodyReleased() throws Exception {
        self().andExpect(jsonPath("$.features").isEmpty())
                .andExpect(jsonPath("$.foodDiary").value(nullValue()))
                .andExpect(jsonPath("$.startPage").value("RECIPES"));
        mockMvc.perform(get("/api/v1/diary/often?today=2026-12-28").with(user(anna.getEmailAddress())))
                .andExpect(status().isNotFound());
        answer("food-diary", "{\"enabled\":true}").andExpect(status().isNotFound());
        answer("start-page", "{\"startPage\":\"DIARY\"}").andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/features").with(admin))
                .andExpect(jsonPath("$[0].feature").value("FOOD_DIARY"))
                .andExpect(jsonPath("$[0].audience").value("NOBODY"));
    }

    @Test
    void selectedPeopleHaveItAndLoseItAgain() throws Exception {
        audience("SELECTED");
        self().andExpect(jsonPath("$.features").isEmpty());

        mockMvc.perform(put(tester()).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.testers[0].emailAddress").value(anna.getEmailAddress()));
        mockMvc.perform(put(tester()).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.testers.length()").value(1));
        self().andExpect(jsonPath("$.features[0]").value("FOOD_DIARY"));

        mockMvc.perform(delete(tester()).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.testers").isEmpty());
        self().andExpect(jsonPath("$.features").isEmpty());
    }

    @Test
    void theAudienceDecidesBeforeTheChosenPeople() throws Exception {
        mockMvc.perform(put(tester()).with(admin)).andExpect(status().isOk());
        audience("NOBODY");
        self().andExpect(jsonPath("$.features").isEmpty());
        audience("EVERYBODY");
        mockMvc.perform(delete(tester()).with(admin)).andExpect(status().isOk());
        self().andExpect(jsonPath("$.features[0]").value("FOOD_DIARY"));
    }

    @Test
    void thePanelCountsWhoTurnedItOnWithoutNamingThem() throws Exception {
        audience("EVERYBODY");
        answer("food-diary", "{\"enabled\":true}").andExpect(status().isOk()).andExpect(jsonPath("$.foodDiary").value(true));
        mockMvc.perform(get("/api/v1/admin/features").with(admin))
                .andExpect(jsonPath("$[0].turnedOn").value(1))
                .andExpect(content().string(not(containsString(anna.getEmailAddress()))));
        answer("food-diary", "{\"enabled\":false}");
        mockMvc.perform(get("/api/v1/admin/features").with(admin)).andExpect(jsonPath("$[0].turnedOn").value(0));
    }

    @Test
    void mealsNobodyEatsAreHidden_butNeverAllOfThem() throws Exception {
        audience("EVERYBODY");
        self().andExpect(jsonPath("$.hiddenDiaryMeals").isEmpty());
        answer("hidden-diary-meals", "{\"meals\":[\"SNACK\",\"BREAKFAST\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.hiddenDiaryMeals[0]").value("BREAKFAST"))
                .andExpect(jsonPath("$.hiddenDiaryMeals[1]").value("SNACK"));
        answer("hidden-diary-meals", "{\"meals\":[\"SNACK\",\"BREAKFAST\",\"LUNCH\",\"DINNER\"]}").andExpect(status().isBadRequest());
        self().andExpect(jsonPath("$.hiddenDiaryMeals.length()").value(2));
    }

    @Test
    void agreeingIsRememberedWithItsTime_andStoppingOpensTheAppWithRecipesAgain() throws Exception {
        audience("EVERYBODY");
        answer("food-diary", "{\"enabled\":true}");
        assertNotNull(userRepository.findByEmailAddress(anna.getEmailAddress()).getFoodDiaryConsentAt());
        answer("start-page", "{\"startPage\":\"DIARY\"}").andExpect(jsonPath("$.startPage").value("DIARY"));

        answer("food-diary", "{\"enabled\":false}")
                .andExpect(jsonPath("$.foodDiary").value(false)).andExpect(jsonPath("$.startPage").value("RECIPES"));
        answer("food-diary", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void onlyAdministratorsDecide() throws Exception {
        mockMvc.perform(put(tester()).with(user(anna.getEmailAddress()))).andExpect(status().isForbidden());
        mockMvc.perform(put(FEATURE + "/testers/999999").with(admin)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/admin/features/SOMETHING/testers/" + anna.getUserId()).with(admin))
                .andExpect(status().isBadRequest());
    }

    private ResultActions self() throws Exception {
        return mockMvc.perform(get("/api/v1/users/self").with(user(anna.getEmailAddress()))).andExpect(status().isOk());
    }

    private ResultActions answer(String question, String body) throws Exception {
        return mockMvc.perform(put("/api/v1/users/self/" + question).with(user(anna.getEmailAddress()))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void audience(String audience) throws Exception {
        mockMvc.perform(put(FEATURE).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"audience\":\"" + audience + "\"}")).andExpect(status().isOk());
    }

    private String tester() {
        return FEATURE + "/testers/" + anna.getUserId();
    }
}
