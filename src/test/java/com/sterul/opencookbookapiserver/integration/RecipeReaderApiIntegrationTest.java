package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestCatalogue.food;
import static com.sterul.opencookbookapiserver.integration.TestCatalogue.name;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneOffset;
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

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

/** What a reader does with a recipe: liking it, cooking it, finding it by another name of an ingredient. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class RecipeReaderApiIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecipeRepository recipeRepository;
    @Autowired
    private IngredientRepository ingredientRepository;
    @Autowired
    private CatalogueFoodRepository foodRepository;

    private String anna;
    private String bert;
    private String stranger;
    private String household;
    private Long recipeId;

    @BeforeEach
    void setUp() throws Exception {
        anna = newAccount("anna");
        bert = newAccount("bert");
        stranger = newAccount("stranger");
        recipeId = recipeRepository.save(Recipe.builder().title("Lasagne").servings(2)
                .owner(userRepository.findByEmailAddress(anna)).build()).getId();
        household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
    }

    @Test
    void everybodyHasTheirOwnFavourites() throws Exception {
        mockMvc.perform(put(recipe("/favourite")).with(user(bert))).andExpect(status().isNoContent());
        mockMvc.perform(put(recipe("/favourite")).with(user(bert))).andExpect(status().isNoContent());
        assertFavourite(bert, true);
        assertFavourite(anna, false);

        mockMvc.perform(delete(recipe("/favourite")).with(user(bert))).andExpect(status().isNoContent());
        assertFavourite(bert, false);
    }

    @Test
    void theLastDayAnybodyOfTheHouseholdCookedItCounts() throws Exception {
        assertLastCooked(anna, null);
        cook(anna, "2026-10-01").andExpect(status().isNoContent());
        cook(bert, "2026-11-01").andExpect(status().isNoContent());
        cook(bert, "2026-11-01").andExpect(status().isNoContent());
        assertLastCooked(anna, "2026-11-01");
        assertLastCooked(bert, "2026-11-01");

        mockMvc.perform(delete(recipe("/cooked/2026-11-01")).with(user(bert))).andExpect(status().isNoContent());
        assertLastCooked(anna, "2026-10-01");
    }

    @Test
    void cookingCountsOnlyWhileBothShareIt() throws Exception {
        cook(anna, "2026-10-01");
        cook(bert, "2026-11-01");

        shareCooking(bert, "false").andExpect(jsonPath("$.shareCooking").value(false));
        assertLastCooked(anna, "2026-10-01");
        assertLastCooked(bert, "2026-11-01");

        // An app that knows nothing of it leaves it as it is.
        shareCooking(bert, "null").andExpect(jsonPath("$.shareCooking").value(false));
        shareCooking(bert, "true").andExpect(jsonPath("$.shareCooking").value(true));
        assertLastCooked(anna, "2026-11-01");
    }

    @Test
    void theCooksDayMayBeAheadOfTheServersButNotInTheFuture() throws Exception {
        var today = LocalDate.now(ZoneOffset.UTC);
        cook(anna, today.plusDays(1).toString()).andExpect(status().isNoContent());
        cook(anna, today.plusDays(3).toString()).andExpect(status().isBadRequest());
        cook(anna, "someday").andExpect(status().isBadRequest());
    }

    @Test
    void whoeverCannotReadTheRecipeNeitherLikesNorCooksIt() throws Exception {
        mockMvc.perform(put(recipe("/favourite")).with(user(stranger))).andExpect(status().isNotFound());
        cook(stranger, "2026-10-01").andExpect(status().isNotFound());
    }

    @Test
    void ingredientsComeWithTheOtherNamesOfTheirFood() throws Exception {
        foodRepository.deleteAll();
        var carrot = food(foodRepository, "custom-carrot", 40, null, name("de", "Karotte"),
                name("de", "Möhre"), name("en", "Carrot"));
        var owner = userRepository.findByEmailAddress(anna);
        var linked = ingredientRepository.save(Ingredient.builder().name("Möhre").owner(owner).catalogueFood(carrot).build());
        ingredientRepository.save(Ingredient.builder().name("Something").owner(owner).build());

        // Anna shares her cookbook with Bert.
        mockMvc.perform(get("/api/v1/ingredients/other-names").with(user(bert)).header("Accept-Language", "de"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ingredientIds[0]").value(linked.getId()))
                .andExpect(jsonPath("$[0].names", containsInAnyOrder("Karotte", "Möhre")));
    }

    private void assertFavourite(String reader, boolean expected) throws Exception {
        mockMvc.perform(get("/api/v1/recipes").with(user(reader))).andExpect(jsonPath("$[0].favourite").value(expected));
        mockMvc.perform(get(recipe("")).with(user(reader))).andExpect(jsonPath("$.favourite").value(expected));
    }

    private void assertLastCooked(String reader, String expected) throws Exception {
        mockMvc.perform(get("/api/v1/recipes").with(user(reader))).andExpect(jsonPath("$[0].lastCookedOn").value(expected));
    }

    private ResultActions cook(String cook, String day) throws Exception {
        return mockMvc.perform(put(recipe("/cooked/" + day)).with(user(cook)));
    }

    private ResultActions shareCooking(String member, String shared) throws Exception {
        return mockMvc.perform(put("/api/v1/households/" + household + "/sharing").with(user(member))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shareRecipes\":false,\"shareCooking\":" + shared + "}"))
                .andExpect(status().isOk());
    }

    private String recipe(String path) {
        return "/api/v1/recipes/" + recipeId + path;
    }

    private String newAccount(String name) {
        return TestAccounts.ensure(userRepository, name + "-" + UUID.randomUUID() + "@example.com").getEmailAddress();
    }
}
