package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class RecipeNoteApiIntegrationTest extends IntegrationTestBase {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecipeRepository recipeRepository;

    private String anna;
    private String bert;
    private String stranger;
    private Long recipeId;

    @BeforeEach
    void setUp() throws Exception {
        anna = newAccount("anna");
        bert = newAccount("bert");
        stranger = newAccount("stranger");
        recipeId = recipeRepository.save(Recipe.builder().title("Lasagne").servings(2)
                .owner(userRepository.findByEmailAddress(anna)).build()).getId();
        var household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
    }

    @Test
    void theOwnerWritesChangesAndRemovesTheNote() throws Exception {
        assertNote(anna, null);

        saveNote(anna, "  Less salt\\nMore basil ").andExpect(status().isNoContent());
        assertNote(anna, "Less salt\nMore basil");

        saveNote(anna, "Less salt").andExpect(status().isNoContent());
        assertNote(anna, "Less salt");

        saveNote(anna, " ").andExpect(status().isNoContent());
        assertNote(anna, null);
    }

    @Test
    void theHouseholdSharesOneNote() throws Exception {
        saveNote(anna, "Less salt");
        assertNote(bert, "Less salt");

        saveNote(bert, "Much less salt").andExpect(status().isNoContent());
        assertNote(anna, "Much less salt");
    }

    @Test
    void whoeverCannotReadTheRecipeCannotWriteItsNote() throws Exception {
        saveNote(stranger, "Hello").andExpect(status().isNotFound());
        assertNote(anna, null);
    }

    @Test
    void aNoteHasALimit() throws Exception {
        saveNote(anna, "a".repeat(Recipe.MAX_NOTE_LENGTH)).andExpect(status().isNoContent());
        saveNote(anna, "a".repeat(Recipe.MAX_NOTE_LENGTH + 1)).andExpect(status().isBadRequest());
    }

    @Test
    void editingTheRecipeKeepsTheNote() throws Exception {
        saveNote(anna, "Less salt");

        mockMvc.perform(put("/api/v1/recipes/" + recipeId).with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Better lasagne\",\"servings\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Better lasagne"))
                .andExpect(jsonPath("$.note").value("Less salt"));
        assertNote(anna, "Less salt");
    }

    @Test
    void aHouseholdCopyStartsWithoutTheNote() throws Exception {
        saveNote(anna, "Less salt");

        assertCopyWithoutNote("/api/v1/recipes/" + recipeId + "/import");
    }

    @Test
    void neitherAShareLinkNorItsCopyCarriesTheNote() throws Exception {
        saveNote(anna, "Less salt");
        var share = mockMvc.perform(post("/api/v1/shares").with(user(anna))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recipeId\":" + recipeId + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String shareId = JsonPath.read(share, "$.shareId");

        var shared = mockMvc.perform(get("/api/v1/shared/" + shareId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(shared).contains("Lasagne").doesNotContain("Less salt");
        assertCopyWithoutNote("/api/v1/shares/" + shareId + "/import");
    }

    private void assertCopyWithoutNote(String copyUrl) throws Exception {
        mockMvc.perform(post(copyUrl).with(user(bert)))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.title").value("Lasagne"))
                .andExpect(jsonPath("$.note").value(Matchers.nullValue()));
    }

    private void assertNote(String reader, String expected) throws Exception {
        mockMvc.perform(get("/api/v1/recipes").with(user(reader)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].note").value(expected));
    }

    /** @param note as it stands inside a JSON string */
    private ResultActions saveNote(String writer, String note) throws Exception {
        return mockMvc.perform(put("/api/v1/recipes/" + recipeId + "/note").with(user(writer))
                .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"" + note + "\"}"));
    }

    private String newAccount(String name) {
        return TestAccounts.ensure(userRepository, name + "-" + UUID.randomUUID() + "@example.com").getEmailAddress();
    }
}
