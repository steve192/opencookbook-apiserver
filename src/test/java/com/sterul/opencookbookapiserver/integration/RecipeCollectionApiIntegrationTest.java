package com.sterul.opencookbookapiserver.integration;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class RecipeCollectionApiIntegrationTest extends IntegrationTestBase {

    private static final String COLLECTIONS = "/api/v1/recipe-collections";
    private static final String GROUPS = "/api/v1/recipe-groups";
    private static final String QUICK = rule("\"maxMinutes\":30,\"diet\":\"VEGETARIAN\",\"mealTypes\":[\"DINNER\"],\"macroStyle\":\"LOW_CARB\"", "");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecipeRepository recipeRepository;

    private String anna;
    private String bert;
    private String stranger;
    private String household;
    private int soup;
    private int bread;

    /** Anna and Bert both share their cookbook with the household. */
    @BeforeEach
    void setUp() throws Exception {
        anna = newAccount("anna");
        bert = newAccount("bert");
        stranger = newAccount("stranger");
        soup = recipe("Soup", anna);
        bread = recipe("Bread", bert);
        household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
        TestHouseholds.share(mockMvc, household, bert);
    }

    @Test
    void aCollectionHoldsEveryRecipeItsOwnerCanRead() throws Exception {
        var foreign = recipe("Secret", stranger);
        var id = create(anna, "For guests", "null");

        fill(anna, id, List.of(soup, bread, foreign), List.of()).andExpect(status().isNoContent());
        listing(anna).andExpect(jsonPath("$[0].title").value("For guests"))
                .andExpect(jsonPath("$[0].mine").value(true))
                .andExpect(jsonPath("$[0].householdIds", contains(household)))
                .andExpect(jsonPath("$[0].recipeIds", containsInAnyOrder(soup, bread)));

        fill(anna, id, List.of(), List.of(soup)).andExpect(status().isNoContent());
        listing(anna).andExpect(jsonPath("$[0].recipeIds", contains(bread)));
    }

    @Test
    void aRecipeOutOfReachComesBackWithTheAccess() throws Exception {
        fill(anna, create(anna, "For guests", "null"), List.of(bread), List.of());

        share(bert, false);
        listing(anna).andExpect(jsonPath("$[0].recipeIds", empty()));
        share(bert, true);
        listing(anna).andExpect(jsonPath("$[0].recipeIds", contains(bread)));
    }

    @Test
    void theHouseholdSeesACollectionUnlessItIsHiddenThere() throws Exception {
        var id = create(anna, "For guests", "null");
        listing(bert).andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].mine").value(false))
                .andExpect(jsonPath("$[0].ownerDisplayName").isNotEmpty())
                .andExpect(jsonPath("$[0].hiddenInHouseholdIds").doesNotExist());
        listing(stranger).andExpect(jsonPath("$", empty()));

        change(anna, id, collection("For guests", "null", '"' + household + '"')).andExpect(status().isNoContent());
        listing(bert).andExpect(jsonPath("$", empty()));
        listing(anna).andExpect(jsonPath("$[0].hiddenInHouseholdIds", contains(household)))
                .andExpect(jsonPath("$[0].householdIds", empty()));
    }

    @Test
    void whatWasHiddenStaysHiddenWhileTheCookbookIsNotShared() throws Exception {
        var id = create(anna, "For guests", "null");
        change(anna, id, collection("For guests", "null", '"' + household + '"'));
        share(anna, false);
        change(anna, id, collection("Renamed", "null", "")).andExpect(status().isNoContent());

        share(anna, true);

        listing(bert).andExpect(jsonPath("$", empty()));
    }

    @Test
    void anAutomaticCollectionKeepsItsRule() throws Exception {
        var id = create(anna, "Quick", QUICK);

        listing(anna).andExpect(jsonPath("$[0].rule.maxMinutes").value(30))
                .andExpect(jsonPath("$[0].rule.diet").value("VEGETARIAN"))
                .andExpect(jsonPath("$[0].rule.mealTypes", contains("DINNER")))
                .andExpect(jsonPath("$[0].rule.macroStyle").value("LOW_CARB"))
                .andExpect(jsonPath("$[0].rule.favourite").value(false))
                .andExpect(jsonPath("$[0].rule.empty").doesNotExist());
        fill(anna, id, List.of(soup), List.of()).andExpect(status().isBadRequest());
        change(anna, id, collection("Quick", "null", "")).andExpect(status().isBadRequest());
    }

    @Test
    void aRuleNeedsAConditionAndOnlyCollectionsFilledByHand() throws Exception {
        tryToCreate(anna, rule("", "")).andExpect(status().isBadRequest());
        tryToCreate(anna, rule("\"macroStyle\":\"BALANCED\"", "")).andExpect(status().isBadRequest());
        tryToCreate(anna, rule("\"mealTypes\":[null]", "")).andExpect(status().isBadRequest());
        tryToCreate(anna, rule("", String.valueOf(create(anna, "Quick", QUICK)))).andExpect(status().isNotFound());
        tryToCreate(anna, rule("", String.valueOf(create(bert, "Bert's", "null")))).andExpect(status().isNotFound());
    }

    @Test
    void aBalancedStyleIsNoCondition() throws Exception {
        create(anna, "Quick", rule("\"maxMinutes\":30,\"macroStyle\":\"BALANCED\"", ""));

        listing(anna).andExpect(jsonPath("$[0].rule.macroStyle").value(nullValue()));
    }

    @Test
    void anAutomaticCollectionIsNotShownToWhoeverCannotSeeWhatFillsIt() throws Exception {
        var source = create(anna, "Low carb", "null");
        create(anna, "Losing weight", rule("", String.valueOf(source)));
        listing(bert).andExpect(jsonPath("$[*].title", contains("Low carb", "Losing weight")));

        change(anna, source, collection("Low carb", "null", '"' + household + '"'));

        listing(bert).andExpect(jsonPath("$", empty()));
        listing(anna).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void deletingACollectionTakesItOutOfTheRulesUsingIt() throws Exception {
        var lowCarb = create(anna, "Low carb", "null");
        var light = create(anna, "Light", "null");
        create(anna, "Losing weight", rule("", lowCarb + "," + light));

        mockMvc.perform(delete(COLLECTIONS + "/" + lowCarb).with(user(anna))).andExpect(status().isNoContent());
        listing(anna).andExpect(jsonPath("$[1].rule.collectionIds", contains(light)));

        // Without any condition the rule would let every recipe in.
        mockMvc.perform(delete(COLLECTIONS + "/" + light).with(user(anna))).andExpect(status().isNoContent());
        listing(anna).andExpect(jsonPath("$[0].rule.collectionIds", contains(light)));
    }

    @Test
    void nobodyElseChangesACollection() throws Exception {
        var id = create(anna, "For guests", "null");

        change(bert, id, collection("Mine now", "null", "")).andExpect(status().isNotFound());
        fill(bert, id, List.of(bread), List.of()).andExpect(status().isNotFound());
        mockMvc.perform(delete(COLLECTIONS + "/" + id).with(user(bert))).andExpect(status().isNotFound());
        listing(anna).andExpect(jsonPath("$[0].title").value("For guests"));
    }

    @Test
    void deletingARecipeTakesItOutOfEveryCollection() throws Exception {
        fill(anna, create(anna, "For guests", "null"), List.of(soup, bread), List.of());

        mockMvc.perform(delete("/api/v1/recipes/" + bread).with(user(bert))).andExpect(status().isOk());

        listing(anna).andExpect(jsonPath("$[0].recipeIds", contains(soup)));
    }

    @Test
    void anOldAppFilesARecipeUnderGroups() throws Exception {
        create(anna, "Quick", QUICK);
        var dinner = create(anna, "Dinner", "null");

        savedByOldApp("[{\"id\":" + dinner + "},{\"title\":\"Winter\"}]")
                .andExpect(jsonPath("$.recipeGroups[*].title", contains("Dinner", "Winter")));
        oldApp(get(GROUPS)).andExpect(jsonPath("$[*].title", contains("Dinner", "Winter")));
        oldApp(get("/api/v1/recipes")).andExpect(jsonPath("$[?(@.id==" + soup + ")].recipeGroups[*].title",
                contains("Dinner", "Winter")));

        savedByOldApp("[{\"id\":" + dinner + "}]").andExpect(jsonPath("$.recipeGroups[*].id", contains(dinner)));
        listing(anna).andExpect(jsonPath("$[1].recipeIds", contains(soup))).andExpect(jsonPath("$[2].recipeIds", empty()));
    }

    @Test
    void anOldAppCannotUseTheGroupOfSomebodyElse() throws Exception {
        var foreign = create(bert, "Bert's", "null");

        savedByOldApp("[{\"id\":" + foreign + "}]").andExpect(status().isNotFound());
        oldApp(post("/api/v1/recipes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Stew\",\"servings\":2,\"recipeGroups\":[{\"id\":" + foreign + "}]}"))
                .andExpect(status().isNotFound());
        oldApp(get("/api/v1/recipes")).andExpect(jsonPath("$[?(@.title=='Stew')]", empty()));
        oldApp(put(GROUPS + "/" + foreign).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Mine\"}"))
                .andExpect(status().isNotFound());
        oldApp(delete(GROUPS + "/" + foreign)).andExpect(status().isNotFound());
    }

    @Test
    void savingARecipeInANewAppLeavesItsCollectionsAlone() throws Exception {
        fill(anna, create(anna, "Dinner", "null"), List.of(soup), List.of());

        mockMvc.perform(put("/api/v1/recipes/" + soup).with(user(anna)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Better soup\",\"servings\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recipeGroups", empty()));

        listing(anna).andExpect(jsonPath("$[0].recipeIds", contains(soup)));
    }

    private ResultActions savedByOldApp(String groups) throws Exception {
        return oldApp(put("/api/v1/recipes/" + soup).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Soup\",\"servings\":2,\"recipeGroups\":" + groups + "}"));
    }

    private ResultActions oldApp(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(user(anna)).header(ApiLevel.HEADER, ApiLevel.L5));
    }

    private ResultActions listing(String reader) throws Exception {
        return mockMvc.perform(get(COLLECTIONS).with(user(reader))).andExpect(status().isOk());
    }

    private int create(String owner, String title, String rule) throws Exception {
        var body = mockMvc.perform(post(COLLECTIONS).with(user(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(collection(title, rule, "")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions tryToCreate(String owner, String rule) throws Exception {
        return mockMvc.perform(post(COLLECTIONS).with(user(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(collection("Automatic", rule, "")));
    }

    private ResultActions change(String who, int id, String body) throws Exception {
        return mockMvc.perform(put(COLLECTIONS + "/" + id).with(user(who))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions fill(String who, int id, List<Integer> added, List<Integer> removed) throws Exception {
        return mockMvc.perform(post(COLLECTIONS + "/" + id + "/recipes").with(user(who))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"added\":%s,\"removed\":%s}".formatted(added, removed)));
    }

    private void share(String member, boolean shared) throws Exception {
        mockMvc.perform(put("/api/v1/households/" + household + "/sharing").with(user(member))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shareRecipes\":" + shared + "}"))
                .andExpect(status().isOk());
    }

    private static String collection(String title, String rule, String hiddenIn) {
        return "{\"title\":\"%s\",\"onStartPage\":true,\"rule\":%s,\"hiddenInHouseholdIds\":[%s]}"
                .formatted(title, rule, hiddenIn);
    }

    private static String rule(String conditions, String collectionIds) {
        return "{%s\"favourite\":false,\"longNotCooked\":false,\"inEveryCollection\":false,\"collectionIds\":[%s]}"
                .formatted(conditions.isEmpty() ? "" : conditions + ",", collectionIds);
    }

    private int recipe(String title, String owner) {
        return recipeRepository.save(Recipe.builder().title(title).servings(2)
                .owner(userRepository.findByEmailAddress(owner)).build()).getId().intValue();
    }

    private String newAccount(String name) {
        return TestAccounts.ensure(userRepository, name + "-" + UUID.randomUUID() + "@example.com").getEmailAddress();
    }
}
