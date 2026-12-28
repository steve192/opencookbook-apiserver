package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestDiary.BASE;
import static com.sterul.opencookbookapiserver.integration.TestDiary.send;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.diary.DishService;

/** Several people eating from one pot: how heavy it is, who had how much, and that nobody adds for somebody else. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class DiaryDishApiIntegrationTest extends IntegrationTestBase {

    private static final String TODAY = "2026-12-28";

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
    @Autowired
    private FeatureReleaseRepository releases;
    @Autowired
    private DishService dishService;

    private String anna;
    private String bert;
    private String household;
    private Long bertId;
    private Long curry;
    private Long rice;

    @BeforeEach
    void setUp() throws Exception {
        TestDiary.releaseToEverybody(releases);
        anna = TestDiary.keeper(userRepository, "anna");
        bert = TestDiary.keeper(userRepository, "bert");
        bertId = userRepository.findByEmailAddress(bert).getUserId();
        var suffix = UUID.randomUUID().toString();
        var chicken = ingredient("chicken " + suffix, 100, 75, Map.of("PAN_FRIED", 70f));
        rice = ingredient("rice " + suffix, 350, 10, Map.of("BOILED", 70f));
        var coconutMilk = ingredient("coconut milk " + suffix, 0, 70, Map.of());
        var owner = userRepository.findByEmailAddress(anna);
        curry = recipeRepository.save(Recipe.builder().title("Curry").servings(4).owner(owner)
                .neededIngredients(new ArrayList<>(List.of(needs(chicken, 600), needs(rice, 200), needs(coconutMilk, 200)))).build()).getId();
        household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
    }

    @Test
    void nobodyWeighedIt_soItIsEstimatedFromWhatTheFoodLosesAndTakesUp() throws Exception {
        // 600 g chicken at 25 % solids become 500 g at 30 %; 200 g rice at 90 % become 600 g at 30 %. 200 g coconut milk stay.
        dish(anna, TODAY).andExpect(status().isOk())
                .andExpect(jsonPath("$.servings").value(4))
                .andExpect(jsonPath("$.pots.length()").value(1))
                .andExpect(jsonPath("$.pots[0].source").value("ESTIMATED"))
                .andExpect(jsonPath("$.pots[0].grams").value(closeTo(1300, 1)))
                .andExpect(jsonPath("$.pots[0].nutrients.energyKcal").value(1300.0))
                .andExpect(jsonPath("$.members[0].id").value(bertId));
    }

    @Test
    void weighedOnceItIsWeighedForEverybody_andForTheNextTime() throws Exception {
        weigh(anna, "2026-12-20", 4, onePot(1600f)).andExpect(status().isOk());
        dish(bert, "2026-12-20").andExpect(jsonPath("$.pots[0].source").value("WEIGHED"))
                .andExpect(jsonPath("$.pots[0].grams").value(1600.0));

        weigh(bert, "2026-12-22", 2, onePot(700f));
        weigh(bert, "2026-12-24", 4, onePot(1200f));
        // 400, 350 and 300 g a serving: the middle one.
        dish(anna, TODAY).andExpect(jsonPath("$.pots[0].source").value("LIKE_LAST_TIME"))
                .andExpect(jsonPath("$.pots[0].grams").value(1400.0));
    }

    @Test
    void riceInItsOwnPotNeedsNoWeighing_andBothPotsAddUpToTheRecipe() throws Exception {
        weigh(anna, TODAY, 4, twoPots(500f)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pots[0].source").value("WEIGHED"))
                .andExpect(jsonPath("$.pots[0].nutrients.energyKcal").value(600.0))
                .andExpect(jsonPath("$.pots[1].source").value("PLAIN_FOOD"))
                .andExpect(jsonPath("$.pots[1].grams").value(closeTo(600, 1)))
                .andExpect(jsonPath("$.pots[1].nutrients.energyKcal").value(700.0))
                .andExpect(jsonPath("$.pots[1].ingredients[0].id").value(rice));
        // The next time it is divided the same way already.
        dish(anna, "2026-12-30").andExpect(jsonPath("$.pots.length()").value(2))
                .andExpect(jsonPath("$.pots[0].source").value("LIKE_LAST_TIME"));
    }

    @Test
    void dividedAnewOnTheSameDay_theNewPotsReplaceTheOld() throws Exception {
        weigh(anna, TODAY, 4, twoPots(500f)).andExpect(status().isOk());
        weigh(anna, TODAY, 4, onePot(1200f)).andExpect(status().isOk());
        weigh(bert, TODAY, 4, twoPots(600f)).andExpect(status().isOk());

        dish(anna, TODAY).andExpect(jsonPath("$.pots.length()").value(2))
                .andExpect(jsonPath("$.pots[0].grams").value(600.0))
                .andExpect(jsonPath("$.pots[1].ingredients[0].id").value(rice));
    }

    @Test
    void cookedForMoreItHoldsMore() throws Exception {
        weigh(anna, TODAY, 8, onePot(null)).andExpect(jsonPath("$.pots[0].nutrients.energyKcal").value(2600.0))
                .andExpect(jsonPath("$.pots[0].grams").value(closeTo(2600, 1)));
    }

    @Test
    void aServedPlateWaitsForItsEater_untilTheyAddIt() throws Exception {
        weigh(anna, TODAY, 4, onePot(1300f)).andExpect(status().isOk());
        serve(TODAY, TODAY, plateOfBert(130)).andExpect(status().isNoContent());
        open(anna, TODAY).andExpect(jsonPath("$").isEmpty());
        open(bert, TODAY).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].recipeId").value(curry))
                .andExpect(jsonPath("$[0].plate.grams[0]").value(130.0))
                .andExpect(jsonPath("$[0].plate.nutrients.energyKcal").value(130.0));
        mockMvc.perform(get(BASE + "/days?from=" + TODAY + "&to=" + TODAY).with(user(bert)))
                .andExpect(jsonPath("$.entries").isEmpty());

        send(mockMvc, bert, put(BASE + "/entries/" + UUID.randomUUID()), TestDiary.entry(TODAY, "Curry", 130,
                "\"recipeId\":" + curry, "\"amount\":130", "\"unit\":\"GRAM\"")).andExpect(status().isOk());
        open(bert, TODAY).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void anEmptyPlateTakesItBack_andOldOnesAreForgotten() throws Exception {
        serve(TODAY, TODAY, plateOfBert(130));
        serve(TODAY, TODAY, plateOfBert(0));
        open(bert, TODAY).andExpect(jsonPath("$").isEmpty());

        // Longer ago than any other test's plates.
        var longAgo = LocalDate.parse("2020-01-01");
        serve(longAgo.toString(), longAgo.toString(), plateOfBert(130));
        assertEquals(0, dishService.forgetPlatesBefore(longAgo));
        assertEquals(1, dishService.forgetPlatesBefore(longAgo.plusDays(1)));
    }

    @Test
    void platesHeavierThanTheDishAndUnknownPotsAreRefused() throws Exception {
        weigh(anna, TODAY, 4, onePot(100f));
        serve(TODAY, TODAY, plateOfBert(130)).andExpect(status().isBadRequest());
        weigh(anna, TODAY, 4, "[{\"ingredientIds\":[]},{\"ingredientIds\":[999999]}]").andExpect(status().isBadRequest());
        weigh(anna, TODAY, 4, "[{\"ingredientIds\":[]},{\"ingredientIds\":[" + rice + "]},{\"ingredientIds\":[" + rice + "]}]")
                .andExpect(status().isBadRequest());
        serve(TODAY, TODAY, "[{\"memberId\":999999,\"grams\":[10]}]").andExpect(status().isBadRequest());
    }

    @Test
    void nobodyFillsAPlateForAMemberWithoutADiary() throws Exception {
        send(mockMvc, bert, put("/api/v1/users/self/food-diary"), "{\"enabled\":false}").andExpect(status().isOk());

        dish(anna, TODAY).andExpect(status().isOk()).andExpect(jsonPath("$.members").isEmpty());
        serve(TODAY, TODAY, plateOfBert(130)).andExpect(status().isBadRequest());
    }

    @Test
    void aPlateLeavesTheWeightSomebodyMeasuredAlone() throws Exception {
        weigh(bert, TODAY, 6, twoPots(500f));
        serve(TODAY, TODAY, "[{\"memberId\":" + bertId + ",\"grams\":[130,50]}]").andExpect(status().isNoContent());
        dish(anna, TODAY).andExpect(jsonPath("$.servings").value(6)).andExpect(jsonPath("$.pots[0].source").value("WEIGHED"));
    }

    @Test
    void anIngredientThatLeftTheRecipeLeavesItsPot() throws Exception {
        weigh(anna, TODAY, 4, twoPots(500f));
        serve(TODAY, TODAY, "[{\"memberId\":" + bertId + ",\"grams\":[130,50]}]");
        var recipe = recipeRepository.findAllWithIngredients().stream()
                .filter(candidate -> candidate.getId().equals(curry)).findFirst().orElseThrow();
        recipe.getNeededIngredients().removeIf(need -> need.getIngredient().getId().equals(rice));
        recipeRepository.save(recipe);

        // What was weighed no longer says what is in the pot.
        dish(anna, TODAY).andExpect(jsonPath("$.pots.length()").value(1)).andExpect(jsonPath("$.pots[0].source").value("ESTIMATED"));
        open(bert, TODAY).andExpect(jsonPath("$[0].plate.nutrients").value(nullValue()));
        weigh(anna, TODAY, 4, onePot(400f)).andExpect(jsonPath("$.pots[0].source").value("WEIGHED"));
    }

    @Test
    void aPlateOfLeftoversIsNotOneOfTheFreshDish() throws Exception {
        weigh(anna, "2026-12-27", 4, onePot(1300f));
        serve("2026-12-27", TODAY, plateOfBert(130));
        mockMvc.perform(put("/api/v1/recipes/" + curry + "/cooked/" + TODAY).with(user(anna)));
        open(bert, TODAY).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].cookedOn").value(TODAY)).andExpect(jsonPath("$[0].plate").value(nullValue()))
                .andExpect(jsonPath("$[1].cookedOn").value("2026-12-27")).andExpect(jsonPath("$[1].plate.grams[0]").value(130.0));
    }

    @Test
    void correctingAnEntryKeepsAPlateThatCameLater() throws Exception {
        var entry = put(BASE + "/entries/" + UUID.randomUUID());
        var curryEaten = TestDiary.entry(TODAY, "Curry", 325, "\"recipeId\":" + curry, "\"amount\":1", "\"unit\":\"SERVING\"");
        send(mockMvc, bert, entry, curryEaten).andExpect(status().isOk());
        serve(TODAY, TODAY, plateOfBert(130));
        send(mockMvc, bert, entry, curryEaten).andExpect(status().isOk());
        open(bert, TODAY).andExpect(jsonPath("$[0].plate.grams[0]").value(130.0));
    }

    @Test
    void strangersFindNoDish() throws Exception {
        dish(TestDiary.keeper(userRepository, "stranger"), TODAY).andExpect(status().isNotFound());
    }

    @Test
    void whatIsPlannedOrCookedIsOffered_unlessThereIsNoRecipe() throws Exception {
        send(mockMvc, anna, put("/api/v1/weekplan/" + TODAY + "?household=" + household),
                "{\"recipes\":[{\"type\":\"SIMPLE_RECIPE\",\"title\":\"Pizza out\"},"
                        + "{\"type\":\"NORMAL_RECIPE\",\"recipeId\":" + curry + ",\"servings\":6}]}").andExpect(status().isOk());
        open(bert, TODAY).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].title").value("Curry"))
                .andExpect(jsonPath("$[0].plannedMealId").isNotEmpty())
                .andExpect(jsonPath("$[0].servings").value(6));
        dish(bert, TODAY).andExpect(jsonPath("$.servings").value(6));

        mockMvc.perform(put("/api/v1/recipes/" + curry + "/cooked/2026-12-27").with(user(anna)));
        open(bert, "2026-12-27").andExpect(jsonPath("$[0].recipeId").value(curry))
                .andExpect(jsonPath("$[0].plannedMealId").value(nullValue()));
    }

    private Long ingredient(String name, float kcal, float water, Map<String, Float> cooked) {
        var food = TestCatalogue.food(foodRepository, name, kcal, null, TestCatalogue.name("en", name));
        food.setWaterGPer100g(water);
        foodRepository.save(food);
        cooked.forEach((state, waterAfter) -> {
            var version = TestCatalogue.food(foodRepository, name + state, kcal, null);
            version.setVariantOf(food);
            version.setStates(new HashSet<>(Set.of(state)));
            version.setWaterGPer100g(waterAfter);
            foodRepository.save(version);
        });
        return ingredientRepository.save(Ingredient.builder().name(name).catalogueFood(food)
                .owner(userRepository.findByEmailAddress(anna)).build()).getId();
    }

    private IngredientNeed needs(Long ingredientId, float grams) {
        return IngredientNeed.builder().ingredient(ingredientRepository.findById(ingredientId).orElseThrow())
                .amount(grams).unit("g").build();
    }

    private ResultActions dish(String reader, String day) throws Exception {
        return mockMvc.perform(get(path(day)).with(user(reader)));
    }

    private ResultActions weigh(String cook, String day, int servings, String pots) throws Exception {
        return send(mockMvc, cook, put(path(day)), "{\"servings\":" + servings + ",\"pots\":" + pots + "}");
    }

    private ResultActions serve(String cookedOn, String servedOn, String plates) throws Exception {
        return send(mockMvc, anna, put(path(cookedOn) + "/plates"),
                "{\"servedOn\":\"" + servedOn + "\",\"plates\":" + plates + "}");
    }

    private ResultActions open(String eater, String day) throws Exception {
        return mockMvc.perform(get(BASE + "/dishes?day=" + day).with(user(eater))).andExpect(status().isOk());
    }

    private String path(String day) {
        return BASE + "/recipes/" + curry + "/dishes/" + day;
    }

    private String plateOfBert(int grams) {
        return "[{\"memberId\":" + bertId + ",\"grams\":[" + grams + "]}]";
    }

    private String twoPots(Float grams) {
        return "[{\"ingredientIds\":[],\"grams\":" + grams + "},{\"ingredientIds\":[" + rice + "]}]";
    }

    private static String onePot(Float grams) {
        return "[{\"ingredientIds\":[],\"grams\":" + grams + "}]";
    }
}
