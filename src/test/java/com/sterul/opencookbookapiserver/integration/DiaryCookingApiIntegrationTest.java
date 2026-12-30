package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestDiary.BASE;
import static com.sterul.opencookbookapiserver.integration.TestDiary.send;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.cronjobs.IngredientDeletionJob;
import com.sterul.opencookbookapiserver.entities.Ingredient;
import com.sterul.opencookbookapiserver.entities.IngredientNeed;
import com.sterul.opencookbookapiserver.entities.diary.UnbrandedFood;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.IngredientRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UnbrandedFoodRepository;
import com.sterul.opencookbookapiserver.repositories.UserDataRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.diary.CookingService;

import org.springframework.transaction.support.TransactionTemplate;

/** Cooking differently from the recipe, or without one, and eating from it. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class DiaryCookingApiIntegrationTest extends IntegrationTestBase {

    private static final String TODAY = "2026-12-28";
    private static final String TOMORROW = "2026-12-29";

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
    private UnbrandedFoodRepository unbrandedFoods;
    @Autowired
    private CookingService cooking;
    @Autowired
    private IngredientDeletionJob ingredientDeletion;
    @Autowired
    private UserDataRepository userData;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transaction;

    private String anna;
    private String bert;
    private String household;
    private Long curry;
    private String chicken;
    private String coconutMilk;
    private String peas;

    @BeforeEach
    void setUp() throws Exception {
        TestDiary.releaseToEverybody(releases);
        anna = TestDiary.keeper(userRepository, "anna");
        bert = TestDiary.keeper(userRepository, "bert");
        var suffix = " " + UUID.randomUUID();
        chicken = "Chicken" + suffix;
        coconutMilk = "Coconut milk" + suffix;
        peas = "Peas" + suffix;
        var plainPeas = TestCatalogue.food(foodRepository, peas, 80f, null, TestCatalogue.name("en", peas));
        for (var cook : List.of(anna, bert)) {
            ingredientRepository.save(Ingredient.builder().name(peas).catalogueFood(plainPeas)
                    .owner(userRepository.findByEmailAddress(cook)).build());
        }
        curry = recipeRepository.save(Recipe.builder().title("Curry" + suffix).servings(4).owner(userRepository.findByEmailAddress(anna))
                .neededIngredients(new ArrayList<>(List.of(needs(chicken, 100, 600), needs(coconutMilk, 200, 400)))).build()).getId();
        household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
    }

    @Test
    void startsLikeTheRecipe_forAsManyAsAreCookedFor() throws Exception {
        start(anna, TODAY, 2, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("COOKING"))
                .andExpect(jsonPath("$.ingredients.length()").value(2))
                .andExpect(jsonPath("$.ingredients[0].name").value(chicken))
                .andExpect(jsonPath("$.ingredients[0].amount").value(300.0))
                .andExpect(jsonPath("$.ingredients[0].written.index").value(0))
                .andExpect(jsonPath("$.ingredients[0].written.amount").value(300.0))
                .andExpect(jsonPath("$.nutrients.energyKcal").value(700.0));
    }

    @Test
    void everybodyAtHomeCooksTheSameDish() throws Exception {
        var dish = id(start(anna, TODAY, 4, false));
        start(bert, TODAY, 2, false).andExpect(jsonPath("$.id").value(dish)).andExpect(jsonPath("$.servings").value(4));
        mockMvc.perform(get(BASE + "/recipes/" + curry + "/cooking?day=" + TODAY).with(user(bert)))
                .andExpect(jsonPath("$.current.id").value(dish)).andExpect(jsonPath("$.remembered").value(nullValue()));
    }

    @Test
    void cookingAgainIsANewDish_andTheFirstStaysAsItIs() throws Exception {
        var started = start(anna, TODAY, 4, false);
        var eaten = id(started);
        putIngredient(anna, eaten, lineOf(started, 0), chicken, "\"amount\":100", "\"unit\":\"g\"");
        eat(anna, TODAY, eaten, 100);
        cookingOf(curry).andExpect(jsonPath("$.current").value(nullValue()));

        var again = start(bert, TODAY, 4, false).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(not(eaten.intValue())))
                .andExpect(jsonPath("$.ingredients[0].amount").value(600.0));
        cook(anna, eaten).andExpect(jsonPath("$.ingredients[0].amount").value(100.0)).andExpect(jsonPath("$.state").value("FINISHED"));
        cookingOf(curry).andExpect(jsonPath("$.current.id").value(id(again)));

        change(anna, id(again), "\"notEatingYet\":true");
        cookingOf(curry).andExpect(jsonPath("$.current").value(nullValue()));
        start(anna, TODAY, 4, false).andExpect(jsonPath("$.id").value(not(id(again).intValue())));
        open(anna, TODAY).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void aDishThatWasOnlyWeighedIsTheOneBeingCooked() throws Exception {
        send(mockMvc, anna, put(BASE + "/recipes/" + curry + "/dishes/" + TODAY),
                "{\"servings\":4,\"pots\":[{\"ingredientIds\":[],\"grams\":800}]}").andExpect(status().isOk());
        weight(anna, id(start(anna, TODAY, 4, false))).andExpect(jsonPath("$.pots[0].source").value("WEIGHED"));
    }

    @Test
    void changedLeftOutAndAddedIngredientsCount() throws Exception {
        var started = start(anna, TODAY, 4, false);
        var dish = id(started);
        putIngredient(bert, dish, lineOf(started, 0), chicken, "\"amount\":500", "\"unit\":\"g\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.nutrients.energyKcal").value(1300.0));
        putIngredient(anna, dish, lineOf(started, 1), coconutMilk, "\"amount\":400", "\"unit\":\"g\"", "\"leftOut\":true")
                .andExpect(jsonPath("$.nutrients.energyKcal").value(500.0))
                .andExpect(jsonPath("$.ingredients[1].leftOut").value(true));
        var added = UUID.randomUUID().toString();
        for (var time = 0; time < 2; time++) {
            putIngredient(bert, dish, added, peas, "\"amount\":100", "\"unit\":\"g\"", "\"step\":2")
                    .andExpect(jsonPath("$.ingredients.length()").value(3))
                    .andExpect(jsonPath("$.ingredients[2].step").value(2))
                    .andExpect(jsonPath("$.ingredients[2].written").value(nullValue()))
                    .andExpect(jsonPath("$.nutrients.energyKcal").value(580.0));
        }
        weight(anna, dish).andExpect(jsonPath("$.pots[0].nutrients.energyKcal").value(580.0));
        mockMvc.perform(delete(path(dish) + "/ingredients/" + added).with(user(anna)))
                .andExpect(jsonPath("$.ingredients.length()").value(2));
        mockMvc.perform(delete(path(dish) + "/ingredients/" + lineOf(started, 0)).with(user(anna)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aProductCountsWithItsOwnValues_andTheRecipesIngredientComesBack() throws Exception {
        var started = start(anna, TODAY, 4, false);
        var dish = id(started);
        var light = number(send(mockMvc, anna, post(BASE + "/foods"),
                "{\"name\":\"Light\",\"unit\":\"MILLILITRE\",\"nutrients\":{\"energyKcal\":75,"
                        + "\"fat\":7,\"saturatedFat\":6,\"carbohydrates\":2,\"sugar\":1,\"protein\":1,\"salt\":0.1}}"), "$.diaryFoodId");
        putIngredient(anna, dish, lineOf(started, 1), coconutMilk, "\"amount\":400", "\"unit\":\"ml\"", "\"diaryFoodId\":" + light)
                .andExpect(jsonPath("$.ingredients[1].product.name").value("Light"))
                .andExpect(jsonPath("$.nutrients.energyKcal").value(closeTo(900, 0.1)))
                .andExpect(jsonPath("$.ingredients[1].warns").value(false));
        // Bert may change the amount of what only Anna could have scanned.
        putIngredient(bert, dish, lineOf(started, 1), peas, "\"amount\":200", "\"unit\":\"g\"")
                .andExpect(jsonPath("$.ingredients[1].product").value(nullValue()))
                .andExpect(jsonPath("$.ingredients[1].name").value(peas))
                .andExpect(jsonPath("$.ingredients[1].written.name").value(coconutMilk));
        putIngredient(bert, dish, lineOf(started, 1), coconutMilk, "\"amount\":400", "\"unit\":\"g\"")
                .andExpect(jsonPath("$.nutrients.energyKcal").value(1400.0));
        assertTrue(ingredientRepository.findByNameAndOwner(coconutMilk, userRepository.findByEmailAddress(bert)).isEmpty());
        putIngredient(anna, dish, lineOf(started, 1), coconutMilk, "\"amount\":1", "\"diaryFoodId\":999999")
                .andExpect(status().isNotFound());
    }

    @Test
    void theRecipeSaysWhatItsAmountWeighs_forAsManyAsAreCookedFor() throws Exception {
        jdbc.update("UPDATE ingredient_need SET amount = 2, unit = 'Dose', note = '400 g' WHERE ingredient_id IN (SELECT id FROM ingredient WHERE name = ?)", chicken);
        jdbc.update("UPDATE ingredient_need SET amount = 1, unit = 'Scheibe' WHERE ingredient_id IN (SELECT id FROM ingredient WHERE name = ?)", coconutMilk);

        start(anna, TODAY, 2, false).andExpect(jsonPath("$.ingredients[0].written.amount").value(1.0))
                .andExpect(jsonPath("$.ingredients[0].written.grams").value(400.0))
                .andExpect(jsonPath("$.ingredients[1].written.grams").value(nullValue()));
    }

    @Test
    void aProductIsCountedBySizesOfItsOwn_inEveryLanguage() throws Exception {
        var started = start(anna, TODAY, 4, false);
        var dish = id(started);
        var product = number(send(mockMvc, anna, post(BASE + "/foods"),
                "{\"name\":\"Light\",\"unit\":\"GRAM\",\"nutrients\":{\"energyKcal\":100,"
                        + "\"fat\":7,\"saturatedFat\":6,\"carbohydrates\":2,\"sugar\":1,\"protein\":1,\"salt\":0.1}}"), "$.diaryFoodId");
        for (var words : Map.of("PIECE", List.of("Stück", "piece", "pieces", "pièce", "pièces"),
                "SLICE", List.of("Scheibe", "Scheiben", "slice", "slices", "tranche", "tranches"),
                "BAR", List.of("Riegel", "bar", "bars", "barre", "barres"),
                "PORTION", List.of("Portion", "Portionen", "portion", "portions"),
                "PACKAGE", List.of("Packung", "Packungen", "package", "packages", "paquet", "paquets")).entrySet()) {
            var amount = "PACKAGE".equals(words.getKey()) ? "" : ",\"amount\":20";
            send(mockMvc, anna, put(BASE + "/foods/" + product + "/sizes"),
                    "{\"packageSize\":150,\"portion\":{\"kind\":\"" + words.getKey() + "\"" + amount + "}}").andExpect(status().isOk());
            for (var word : words.getValue()) {
                putIngredient(anna, dish, lineOf(started, 1), coconutMilk, "\"amount\":3", "\"unit\":\"" + word + "\"", "\"diaryFoodId\":" + product)
                        .andExpect(jsonPath("$.ingredients[1].energyKcal").value("PACKAGE".equals(words.getKey()) ? 450.0 : 60.0));
            }
        }
    }

    @Test
    void onlyWhatDiffersFromShopToShopIsWorthScanning() throws Exception {
        var started = start(anna, TODAY, 4, false).andExpect(jsonPath("$.ingredients[0].energyKcal").value(600.0))
                .andExpect(jsonPath("$.ingredients[0].worthScanning").value(true));
        transaction.executeWithoutResult(status -> unbrandedFoods.save(new UnbrandedFood(
                recipeRepository.findById(curry).orElseThrow().getNeededIngredients().get(0).getIngredient().getCatalogueFood())));
        cook(anna, id(started)).andExpect(jsonPath("$.ingredients[0].worthScanning").value(false))
                .andExpect(jsonPath("$.ingredients[1].worthScanning").value(true));

        putIngredient(anna, id(started), lineOf(started, 0), "Something " + UUID.randomUUID(), "\"amount\":1")
                .andExpect(jsonPath("$.ingredients[0].worthScanning").value(true))
                .andExpect(jsonPath("$.ingredients[0].energyKcal").value(nullValue()));
        putIngredient(anna, id(started), lineOf(started, 0), chicken, "\"leftOut\":true")
                .andExpect(jsonPath("$.ingredients[0].worthScanning").value(false));

        transaction.executeWithoutResult(status -> {
            var guessed = ingredientRepository.findByNameAndOwner(chicken, userRepository.findByEmailAddress(anna)).orElseThrow();
            guessed.setLinkSource(Ingredient.LinkSource.AUTO);
            guessed.setLinkConfidence(0.1f);
        });
        putIngredient(anna, id(started), lineOf(started, 0), chicken, "\"amount\":1", "\"unit\":\"g\"")
                .andExpect(jsonPath("$.ingredients[0].worthScanning").value(true));
    }

    @Test
    void likeLastTime_scaled_withWhatTheRecipeGotSince() throws Exception {
        var started = start(anna, "2026-12-20", 4, false);
        var dish = id(started);
        putIngredient(anna, dish, lineOf(started, 0), chicken, "\"amount\":500", "\"unit\":\"g\"");
        putIngredient(anna, dish, UUID.randomUUID().toString(), peas, "\"amount\":100", "\"unit\":\"g\"");
        change(anna, dish, "\"remembered\":true").andExpect(jsonPath("$.remembered").value(true));
        // Not remembered, so it doesn't matter.
        start(anna, "2026-12-22", 4, false);
        transaction.executeWithoutResult(status -> {
            var recipe = recipeRepository.findById(curry).orElseThrow();
            recipe.getNeededIngredients().removeIf(need -> need.getIngredient().getName().equals(coconutMilk));
            recipe.getNeededIngredients().add(needs("Rice " + UUID.randomUUID(), 350, 200));
        });

        start(bert, TODAY, 8, true).andExpect(jsonPath("$.ingredients.length()").value(3))
                .andExpect(jsonPath("$.ingredients[0].amount").value(1000.0))
                .andExpect(jsonPath("$.ingredients[0].written.amount").value(1200.0))
                .andExpect(jsonPath("$.ingredients[1].amount").value(400.0))
                .andExpect(jsonPath("$.ingredients[2].name").value(peas))
                .andExpect(jsonPath("$.ingredients[2].amount").value(200.0))
                .andExpect(jsonPath("$.remembered").value(false));
    }

    @Test
    void anEarlierWeightSaysWhatOtherAmountsWeigh() throws Exception {
        // 1000 g went in and 800 g were left.
        send(mockMvc, anna, put(BASE + "/recipes/" + curry + "/dishes/2026-12-20"),
                "{\"servings\":4,\"pots\":[{\"ingredientIds\":[],\"grams\":800}]}").andExpect(status().isOk());
        var started = start(anna, TODAY, 4, false);
        putIngredient(anna, id(started), lineOf(started, 0), chicken, "\"amount\":1100", "\"unit\":\"g\"");
        weight(anna, id(started)).andExpect(jsonPath("$.pots[0].source").value("LIKE_LAST_TIME"))
                .andExpect(jsonPath("$.pots[0].grams").value(closeTo(1200, 0.1)));
    }

    @Test
    void withoutARecipe_everybodyAtHomeCanEatFromIt() throws Exception {
        var dish = id(startFreely(anna, "\"title\":\"\"", "\"servings\":2"));
        putIngredient(anna, dish, UUID.randomUUID().toString(), peas, "\"amount\":500", "\"unit\":\"g\"").andExpect(status().isOk());
        open(bert, TODAY).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].dishId").value(dish))
                .andExpect(jsonPath("$[0].recipeId").value(nullValue())).andExpect(jsonPath("$[0].state").value("COOKING"))
                .andExpect(jsonPath("$[0].picture").isNotEmpty());
        send(mockMvc, bert, put(path(dish) + "/weight"), "{\"servings\":2,\"pots\":[{\"ingredientIds\":[],\"grams\":400}]}")
                .andExpect(jsonPath("$.pots[0].source").value("WEIGHED")).andExpect(jsonPath("$.recipeId").value(nullValue()));
        var bertId = userRepository.findByEmailAddress(bert).getUserId();
        send(mockMvc, anna, put(path(dish) + "/plates"),
                "{\"servedOn\":\"" + TODAY + "\",\"plates\":[{\"memberId\":" + bertId + ",\"grams\":[200]}]}")
                .andExpect(status().isNoContent());
        open(bert, TODAY).andExpect(jsonPath("$[0].plate.nutrients.energyKcal").value(200.0));

        eat(bert, TODAY, dish, 200).andExpect(status().isOk()).andExpect(jsonPath("$.dishId").value(dish))
                .andExpect(jsonPath("$.picture").isNotEmpty());
        open(bert, TOMORROW).andExpect(jsonPath("$[0].state").value("FINISHED")).andExpect(jsonPath("$[0].plate").value(nullValue()));
        open(bert, "2026-12-31").andExpect(jsonPath("$.length()").value(1));
        open(bert, "2027-01-01").andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void notEatingYet_isOfferedUntilSomebodyEats() throws Exception {
        var dish = id(startFreely(anna, "\"title\":\"Soup\"", "\"servings\":2"));
        change(anna, dish, "\"notEatingYet\":true").andExpect(jsonPath("$.state").value("KEPT"));
        open(bert, "2027-01-20").andExpect(jsonPath("$[0].title").value("Soup"));
        eat(anna, "2027-01-20", dish, 100);
        open(bert, "2027-01-23").andExpect(jsonPath("$.length()").value(1));
        open(bert, "2027-01-24").andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void unfinishedOnesAreForgottenAfterAWhile_othersStay() throws Exception {
        var unfinished = id(startFreely(anna, "\"servings\":2"));
        var kept = id(startFreely(anna, "\"servings\":2"));
        var forAnEarlierDay = id(startFreelyOn(anna, "2020-01-01", "\"servings\":2"));
        var stillFilled = id(startFreely(anna, "\"servings\":2"));
        change(anna, kept, "\"notEatingYet\":true");
        jdbc.update("UPDATE cooked_dish SET last_change = now() - interval '9 days' WHERE id IN (?, ?, ?)", unfinished, kept, stillFilled);
        putIngredient(anna, stillFilled, UUID.randomUUID().toString(), "rice", "\"amount\":100", "\"unit\":\"g\"", "\"leftOut\":false")
                .andExpect(status().isOk());
        assertEquals(1, cooking.forgetUnfinished(Instant.now().minus(Duration.ofDays(7))));
        cook(anna, forAnEarlierDay).andExpect(status().isOk());
        cook(anna, unfinished).andExpect(status().isNotFound());
        cook(anna, stillFilled).andExpect(status().isOk());
        cook(anna, kept).andExpect(status().isOk());
    }

    @Test
    void aMealThatIsOnlyANameIsCookedTogether() throws Exception {
        var planned = send(mockMvc, anna, put("/api/v1/weekplan/" + TODAY + "?household=" + household),
                "{\"recipes\":[{\"type\":\"SIMPLE_RECIPE\",\"title\":\"Stir-fry\"}]}").andExpect(status().isOk());
        String meal = JsonPath.read(planned.andReturn().getResponse().getContentAsString(), "$.recipes[0].id");
        var dish = id(startFreely(anna, "\"title\":\"Stir-fry\"", "\"servings\":2", "\"plannedMealId\":\"" + meal + "\""));
        startFreely(bert, "\"servings\":3", "\"plannedMealId\":\"" + meal + "\"").andExpect(jsonPath("$.id").value(dish));
        open(bert, TODAY).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].plannedMealId").value(meal));
        eat(bert, TODAY, dish, 100);
        startFreely(anna, "\"servings\":2", "\"plannedMealId\":\"" + meal + "\"").andExpect(jsonPath("$.id").value(not(dish.intValue())));
    }

    @Test
    void aMealTwoPeopleStartAtOnceIsOneDish() throws Exception {
        var planned = send(mockMvc, anna, put("/api/v1/weekplan/" + TOMORROW + "?household=" + household),
                "{\"recipes\":[{\"type\":\"SIMPLE_RECIPE\",\"title\":\"Stir-fry\"}]}");
        String meal = JsonPath.read(planned.andReturn().getResponse().getContentAsString(), "$.recipes[0].id");
        try (var cooks = Executors.newFixedThreadPool(2)) {
            var started = cooks.invokeAll(List.of(anna, bert).stream()
                    .map(cook -> (Callable<Long>) () -> id(startFreely(cook, "\"servings\":2", "\"plannedMealId\":\"" + meal + "\"")))
                    .toList());
            assertEquals(started.getFirst().get(), started.getLast().get());
        }
    }

    @Test
    void whatIsLeftOutOfAChangeStays() throws Exception {
        var dish = id(startFreely(anna, "\"servings\":2"));
        change(bert, dish, "\"title\":\"Soup\"");
        change(anna, dish, "\"servings\":3").andExpect(jsonPath("$.title").value("Soup")).andExpect(jsonPath("$.servings").value(3));
        change(bert, dish, "\"remembered\":true").andExpect(jsonPath("$.servings").value(3));
        change(anna, dish, "\"title\":\"\"").andExpect(jsonPath("$.title").value(""))
                .andExpect(jsonPath("$.remembered").value(true));
        change(anna, dish, "\"servings\":0").andExpect(status().isBadRequest());
    }

    @Test
    void aPotOnlyOneOfThemKnowsIsInNobodysWay() throws Exception {
        var clara = TestDiary.keeper(userRepository, "clara");
        TestHouseholds.join(mockMvc, TestHouseholds.start(mockMvc, clara, "Hers"), clara, bert);
        var pot = number(send(mockMvc, clara, post(BASE + "/pots"), "{\"name\":\"Wok\",\"grams\":900}"), "$.id");
        var dish = id(startFreely(anna, "\"servings\":2"));
        choosePot(anna, dish, pot).andExpect(status().isNotFound());
        choosePot(bert, dish, pot).andExpect(jsonPath("$.potId").value(pot));
        change(anna, dish, "\"servings\":3").andExpect(status().isOk()).andExpect(jsonPath("$.potId").value(pot));
        choosePot(anna, dish, null).andExpect(jsonPath("$.potId").value(nullValue()));
    }

    @Test
    void anEarlierWeightCountsByServings_whereNobodyKnowsWhatWentIn() throws Exception {
        var unknown = ingredientRepository.save(Ingredient.builder().name("My spice " + UUID.randomUUID())
                .owner(userRepository.findByEmailAddress(anna)).build());
        transaction.executeWithoutResult(status -> {
            var needs = recipeRepository.findById(curry).orElseThrow().getNeededIngredients();
            needs.clear();
            needs.add(IngredientNeed.builder().ingredient(unknown).amount(2f).unit("g").build());
        });
        send(mockMvc, anna, put(BASE + "/recipes/" + curry + "/dishes/2026-12-20"),
                "{\"servings\":4,\"pots\":[{\"ingredientIds\":[],\"grams\":800}]}").andExpect(status().isOk());
        weight(anna, id(start(anna, TODAY, 2, false))).andExpect(jsonPath("$.pots[0].source").value("LIKE_LAST_TIME"))
                .andExpect(jsonPath("$.pots[0].grams").value(400.0));
    }

    @Test
    void keptAsARecipeOnlyOnce() throws Exception {
        var dish = id(startFreely(anna, "\"title\":\"Pea soup\"", "\"servings\":3"));
        putIngredient(anna, dish, UUID.randomUUID().toString(), peas, "\"amount\":500", "\"unit\":\"g\"");
        for (var time = 0; time < 2; time++) {
            mockMvc.perform(post(path(dish) + "/recipe").with(user(bert))).andExpect(status().isNoContent());
        }
        var recipes = recipeRepository.findAllWithIngredients().stream()
                .filter(recipe -> recipe.getOwner().getEmailAddress().equals(bert)).toList();
        assertEquals(1, recipes.size());
        assertEquals("Pea soup", recipes.getFirst().getTitle());
        assertEquals(3, recipes.getFirst().getServings());
        assertEquals(peas, recipes.getFirst().getNeededIngredients().getFirst().getIngredient().getName());

        var nameless = id(startFreely(anna, "\"servings\":3"));
        mockMvc.perform(post(path(nameless) + "/recipe").with(user(anna))).andExpect(status().isBadRequest());
    }

    @Test
    void mealsFromPreviousDaysAreFoundByName() throws Exception {
        var soup = id(startFreelyOn(anna, "2026-12-10", "\"title\":\"Pea soup\"", "\"servings\":2"));
        startFreelyOn(anna, "2026-12-11", "\"title\":\"Never finished\"", "\"servings\":2");
        eat(anna, "2026-12-10", soup, 100);
        var tracked = id(start(anna, "2026-12-12", 4, false));
        eat(anna, "2026-12-12", tracked, 100);
        for (var day : List.of("2026-12-12", "2026-12-14")) {
            mockMvc.perform(put("/api/v1/recipes/" + curry + "/cooked/" + day).with(user(anna))).andExpect(status().is2xxSuccessful());
        }
        earlier(bert, "").andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].cookedOn").value("2026-12-14")).andExpect(jsonPath("$[0].dishId").value(nullValue()))
                .andExpect(jsonPath("$[1].dishId").value(tracked)).andExpect(jsonPath("$[1].recipeId").value(curry))
                .andExpect(jsonPath("$[2].dishId").value(soup));
        earlier(bert, "EA so").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].title").value("Pea soup"));
        earlier(bert, "%").andExpect(jsonPath("$").isEmpty());
        earlier(TestDiary.keeper(userRepository, "stranger"), "").andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aRecipeCookedTwiceOnADayIsFoundTwice() throws Exception {
        var noon = id(start(anna, "2026-12-12", 4, false));
        eat(anna, "2026-12-12", noon, 100);
        var evening = id(start(anna, "2026-12-12", 2, false));
        eat(anna, "2026-12-12", evening, 100);
        earlier(bert, "").andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].dishId").value(evening))
                .andExpect(jsonPath("$[1].dishId").value(noon));
    }

    @Test
    void anOlderAppEatsFromADishByItsRecipe() throws Exception {
        var dish = id(start(anna, TODAY, 4, false));
        change(anna, dish, "\"notEatingYet\":true");
        send(mockMvc, bert, put(BASE + "/entries/" + UUID.randomUUID()),
                TestDiary.entry(TOMORROW, "Curry", 100, "\"recipeId\":" + curry)).andExpect(status().isOk());
        cook(anna, dish).andExpect(jsonPath("$.state").value("FINISHED"));
    }

    @Test
    void strangersFindNothing() throws Exception {
        var stranger = TestDiary.keeper(userRepository, "stranger");
        var started = start(anna, TODAY, 4, false);
        var dish = id(started);
        cook(stranger, dish).andExpect(status().isNotFound());
        weight(stranger, dish).andExpect(status().isNotFound());
        change(stranger, dish, "\"servings\":4").andExpect(status().isNotFound());
        putIngredient(stranger, dish, lineOf(started, 0), chicken, "\"amount\":1").andExpect(status().isNotFound());
        mockMvc.perform(delete(path(dish)).with(user(stranger))).andExpect(status().isNotFound());
        // Nor can they take over an ingredient by its id.
        putIngredient(stranger, id(startFreely(stranger, "\"servings\":1")), lineOf(started, 0), chicken, "\"amount\":1")
                .andExpect(status().isNotFound());
        eat(stranger, TODAY, dish, 100).andExpect(status().isOk()).andExpect(jsonPath("$.dishId").value(nullValue()));
        cook(anna, dish).andExpect(jsonPath("$.state").value("COOKING"));
    }

    @Test
    void deletingADishLeavesWhatWasEaten() throws Exception {
        var dish = id(startFreely(anna, "\"servings\":2"));
        eat(bert, TODAY, dish, 100);
        mockMvc.perform(delete(path(dish)).with(user(bert))).andExpect(status().isNoContent());
        mockMvc.perform(get(BASE + "/days?from=" + TODAY + "&to=" + TODAY).with(user(bert)))
                .andExpect(jsonPath("$.entries.length()").value(1)).andExpect(jsonPath("$.entries[0].dishId").value(nullValue()));
    }

    @Test
    void olderAppsSeeOnlyDishesWithARecipe_andKeepTheDishOfAnEntry() throws Exception {
        var dish = id(startFreely(anna, "\"servings\":2"));
        start(anna, TODAY, 4, false);
        mockMvc.perform(get(BASE + "/dishes?day=" + TODAY).with(user(bert)).header("CookPal-Api-Level", "8"))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].recipeId").value(curry));
        var entry = put(BASE + "/entries/" + UUID.randomUUID());
        send(mockMvc, bert, entry, TestDiary.entry(TODAY, "Soup", 100, "\"dishId\":" + dish));
        send(mockMvc, bert, entry, TestDiary.entry(TODAY, "Soup", 150)).andExpect(jsonPath("$.dishId").value(dish));
    }

    @Test
    void whatWentInIsNotTidiedAway_andIsPartOfOnesData() throws Exception {
        var alone = TestDiary.keeper(userRepository, "alone");
        var dish = id(startFreely(alone, "\"title\":\"Pea soup\"", "\"servings\":2"));
        putIngredient(alone, dish, UUID.randomUUID().toString(), peas, "\"amount\":500", "\"unit\":\"g\"");
        send(mockMvc, alone, post(BASE + "/pots"), "{\"name\":\"Big pot\",\"grams\":1240}").andExpect(status().isCreated());
        jdbc.update("UPDATE ingredient SET created_on = now() - interval '9 days' WHERE name = ?", peas);
        ingredientDeletion.deleteUnlinkedIngredients();
        cook(alone, dish).andExpect(jsonPath("$.ingredients.length()").value(1));

        var userId = userRepository.findByEmailAddress(alone).getUserId();
        assertTrue(dataOf("cooked-dishes", userId).contains(peas));
        assertTrue(dataOf("kitchen-pots", userId).contains("Big pot"));

        mockMvc.perform(delete(BASE).with(user(alone))).andExpect(status().isNoContent());
        cook(alone, dish).andExpect(status().isNotFound());
    }

    @Test
    void aPotSaysWhatItWeighsEmpty_forEverybodyAtHome() throws Exception {
        var pot = number(send(mockMvc, anna, post(BASE + "/pots"), "{\"name\":\"Big pot\",\"grams\":1240}"), "$.id");
        mockMvc.perform(get(BASE + "/pots").with(user(bert))).andExpect(jsonPath("$[0].name").value("Big pot"));
        var dish = id(start(bert, TODAY, 4, false));
        choosePot(bert, dish, pot).andExpect(jsonPath("$.potId").value(pot));
        weight(anna, dish).andExpect(jsonPath("$.emptyPot").value(1240.0));

        var stranger = TestDiary.keeper(userRepository, "stranger");
        mockMvc.perform(delete(BASE + "/pots/" + pot).with(user(stranger))).andExpect(status().isNotFound());
        mockMvc.perform(delete(BASE + "/pots/" + pot).with(user(bert))).andExpect(status().isNoContent());
        cook(anna, dish).andExpect(jsonPath("$.potId").value(nullValue()));
    }

    private String dataOf(String kind, Long userId) {
        return transaction.execute(status -> {
            try (var rows = userData.read(kind, userId)) {
                return rows.collect(Collectors.joining());
            }
        });
    }

    private IngredientNeed needs(String name, float kcal, float grams) {
        var food = TestCatalogue.food(foodRepository, name, kcal, null, TestCatalogue.name("en", name));
        var ingredient = ingredientRepository.save(Ingredient.builder().name(name).catalogueFood(food)
                .owner(userRepository.findByEmailAddress(anna)).build());
        return IngredientNeed.builder().ingredient(ingredient).amount(grams).unit("g").build();
    }

    private ResultActions start(String cook, String day, int servings, boolean likeLastTime) throws Exception {
        return send(mockMvc, cook, post(BASE + "/dishes"), "{\"recipeId\":" + curry + ",\"servings\":" + servings
                + ",\"cookedOn\":\"" + day + "\",\"likeLastTime\":" + likeLastTime + "}");
    }

    private ResultActions startFreely(String cook, String... fields) throws Exception {
        return startFreelyOn(cook, TODAY, fields);
    }

    private ResultActions startFreelyOn(String cook, String day, String... fields) throws Exception {
        return send(mockMvc, cook, post(BASE + "/dishes"), "{\"cookedOn\":\"" + day + "\"," + String.join(",", fields) + "}");
    }

    private ResultActions change(String cook, Long dish, String... fields) throws Exception {
        return send(mockMvc, cook, put(path(dish)), "{" + String.join(",", fields) + "}");
    }

    private ResultActions choosePot(String cook, Long dish, Long pot) throws Exception {
        return send(mockMvc, cook, put(path(dish) + "/pot"), "{\"potId\":" + pot + "}");
    }

    private ResultActions putIngredient(String cook, Long dish, String line, String name, String... fields) throws Exception {
        return send(mockMvc, cook, put(path(dish) + "/ingredients/" + line),
                "{\"name\":\"" + name + "\"," + String.join(",", fields) + "}");
    }

    private ResultActions eat(String eater, String day, Long dish, float kcal) throws Exception {
        return send(mockMvc, eater, put(BASE + "/entries/" + UUID.randomUUID()),
                TestDiary.entry(day, "Eaten", kcal, "\"dishId\":" + dish));
    }

    private ResultActions cook(String reader, Long dish) throws Exception {
        return mockMvc.perform(get(path(dish)).with(user(reader)));
    }

    private ResultActions cookingOf(Long recipe) throws Exception {
        return mockMvc.perform(get(BASE + "/recipes/" + recipe + "/cooking?day=" + TODAY).with(user(anna))).andExpect(status().isOk());
    }

    private ResultActions weight(String reader, Long dish) throws Exception {
        return mockMvc.perform(get(path(dish) + "/weight").with(user(reader)));
    }

    private ResultActions open(String eater, String day) throws Exception {
        return mockMvc.perform(get(BASE + "/dishes?day=" + day).with(user(eater))).andExpect(status().isOk());
    }

    private ResultActions earlier(String eater, String query) throws Exception {
        return mockMvc.perform(get(BASE + "/dishes/earlier").param("before", TODAY).param("query", query).with(user(eater)))
                .andExpect(status().isOk());
    }

    private static String path(Long dish) {
        return BASE + "/dishes/" + dish;
    }

    private static Long id(ResultActions started) throws Exception {
        return number(started, "$.id");
    }

    private static Long number(ResultActions answer, String path) throws Exception {
        return ((Number) JsonPath.read(answer.andReturn().getResponse().getContentAsString(), path)).longValue();
    }

    private static String lineOf(ResultActions started, int index) throws Exception {
        return JsonPath.read(started.andReturn().getResponse().getContentAsString(), "$.ingredients[" + index + "].id");
    }
}
