package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestDiary.BASE;
import static com.sterul.opencookbookapiserver.integration.TestDiary.entry;
import static com.sterul.opencookbookapiserver.integration.TestDiary.send;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.recipe.Recipe;
import com.sterul.opencookbookapiserver.repositories.AuditLogRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryEntryRepository;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.RecipeRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.UserService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/** Entries, targets and what they add up to; and that nobody else ever sees them. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class FoodDiaryApiIntegrationTest extends IntegrationTestBase {

    private static final String DAY = "2026-12-28";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecipeRepository recipeRepository;
    @Autowired
    private DiaryEntryRepository entryRepository;
    @Autowired
    private AuditLogRepository auditLog;
    @Autowired
    private FeatureReleaseRepository releases;
    @Autowired
    private UserService userService;

    private String anna;
    private String bert;

    @BeforeEach
    void setUp() {
        TestDiary.releaseToEverybody(releases);
        anna = TestDiary.keeper(userRepository, "anna");
        bert = TestDiary.keeper(userRepository, "bert");
    }

    @Test
    void anEntrySentTwiceIsThereOnce_andTheLastChangeWins() throws Exception {
        var id = UUID.randomUUID().toString();
        save(id, entry(DAY, "Banana", 112)).andExpect(status().isOk());
        save(id, entry(DAY, "Banana", 112)).andExpect(status().isOk());
        save(id, entry(DAY, "Large banana", 140)).andExpect(status().isOk());

        days(anna).andExpect(jsonPath("$.entries.length()").value(1))
                .andExpect(jsonPath("$.entries[0].name").value("Large banana"))
                .andExpect(jsonPath("$.entries[0].nutrients.energyKcal").value(140.0))
                .andExpect(jsonPath("$.entries[0].nutrients.salt").value(nullValue()));

        remove(id, anna).andExpect(status().isNoContent());
        remove(id, anna).andExpect(status().isNoContent());
        days(anna).andExpect(jsonPath("$.entries").isEmpty());
    }

    @Test
    void nobodyElseGetsADiary_notEvenTheHousehold() throws Exception {
        var household = TestHouseholds.start(mockMvc, anna, "Home");
        TestHouseholds.join(mockMvc, household, anna, bert);
        var id = UUID.randomUUID().toString();
        save(id, entry(DAY, "Banana", 112));

        days(bert).andExpect(jsonPath("$.entries").isEmpty());
        send(mockMvc, bert, put(BASE + "/entries/" + id), entry(DAY, "Mine now", 1)).andExpect(status().isNotFound());
        remove(id, bert).andExpect(status().isNotFound());
        days(anna).andExpect(jsonPath("$.entries[0].name").value("Banana"));
    }

    @Test
    void withoutTheirConsentNothingIsStored() throws Exception {
        var user = userRepository.findByEmailAddress(anna);
        user.setFoodDiary(null);
        userRepository.save(user);
        save(UUID.randomUUID().toString(), entry(DAY, "Banana", 112)).andExpect(status().isForbidden());
        days(anna).andExpect(status().isForbidden());
    }

    @Test
    void thePastStaysWhenARecipeChangesOrGoes() throws Exception {
        var recipe = recipeRepository.save(Recipe.builder().title("Lasagne").servings(2)
                .owner(userRepository.findByEmailAddress(anna)).build());
        save(UUID.randomUUID().toString(), entry(DAY, "Lasagne", 640, "\"recipeId\":" + recipe.getId(),
                "\"amount\":1.25", "\"unit\":\"SERVING\""));
        days(anna).andExpect(jsonPath("$.entries[0].recipeId").value(recipe.getId()));

        recipeRepository.delete(recipe);
        days(anna).andExpect(jsonPath("$.entries[0].recipeId").value(nullValue()))
                .andExpect(jsonPath("$.entries[0].name").value("Lasagne"))
                .andExpect(jsonPath("$.entries[0].amount").value(1.25));
    }

    @Test
    void anEntryArrivingAfterItsRecipeIsGoneIsKept_andSomebodyElsesRecipeIsNotLinked() throws Exception {
        var foreign = recipeRepository.save(Recipe.builder().title("Secret").servings(2)
                .owner(userRepository.findByEmailAddress(bert)).build());
        save(UUID.randomUUID().toString(), entry(DAY, "Soup", 200, "\"recipeId\":999999", "\"diaryFoodId\":999999"))
                .andExpect(status().isOk());
        save(UUID.randomUUID().toString(), entry(DAY, "Secret", 200, "\"recipeId\":" + foreign.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recipeId").value(nullValue()));
        days(anna).andExpect(jsonPath("$.entries.length()").value(2));
    }

    @Test
    void impossibleEntriesAreRefused() throws Exception {
        var id = UUID.randomUUID().toString();
        save(id, entry(DAY, "Banana", -1)).andExpect(status().isBadRequest());
        save(id, entry(DAY, " ", 100)).andExpect(status().isBadRequest());
        save(id, entry(DAY, "Banana", 100, "\"amount\":2")).andExpect(status().isBadRequest());
        save(id, entry("someday", "Banana", 100)).andExpect(status().isBadRequest());
        save("not-an-id", entry(DAY, "Banana", 100)).andExpect(status().isBadRequest());
        save(id, "{\"day\":\"" + DAY + "\",\"meal\":\"LUNCH\",\"name\":\"x\",\"nutrients\":{}}").andExpect(status().isBadRequest());
    }

    @Test
    void aNewTargetLeavesTheDaysBeforeAlone() throws Exception {
        target("2026-12-01", 2000).andExpect(status().isOk());
        target("2026-12-20", 1800);
        target("2026-12-20", 1900).andExpect(jsonPath("$.energyKcal").value(1900));

        days(anna).andExpect(jsonPath("$.targets.length()").value(2))
                .andExpect(jsonPath("$.targets[0].energyKcal").value(2000))
                .andExpect(jsonPath("$.targets[1].validFrom").value("2026-12-20"));
        target("2026-12-21", 1199).andExpect(status().isBadRequest());
        send(mockMvc, anna, put(BASE + "/targets/current"), "{\"validFrom\":\"2026-12-22\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.energyKcal").value(nullValue()));
    }

    @Test
    void aTargetIsDividedIntoMeals_andMoreAtTheWeekend() throws Exception {
        target("2026-12-01", 2000).andExpect(jsonPath("$.mealShares").value(nullValue()))
                .andExpect(jsonPath("$.weekendExtraPercent").value(0));
        target("2026-12-20", 2000, shares(20, 30, 40, 10), "\"weekendExtraPercent\":20").andExpect(status().isOk())
                .andExpect(jsonPath("$.mealShares.dinner").value(40)).andExpect(jsonPath("$.weekendExtraPercent").value(20));
        days(anna).andExpect(jsonPath("$.targets[0].mealShares").value(nullValue()))
                .andExpect(jsonPath("$.targets[1].mealShares.snack").value(10));

        target("2026-12-20", 2000, shares(20, 30, 40, 20)).andExpect(status().isBadRequest());
        target("2026-12-20", 2000, shares(-20, 30, 40, 50)).andExpect(status().isBadRequest());
        target("2026-12-20", 2000, "\"mealShares\":{\"breakfast\":100}").andExpect(status().isBadRequest());
        // 1200 on the other days.
        target("2026-12-20", 1269, "\"weekendExtraPercent\":20").andExpect(status().isOk());
        target("2026-12-20", 1260, "\"weekendExtraPercent\":20").andExpect(status().isBadRequest());
    }

    @Test
    void olderAppsKeepHowADayIsDivided_asFarAsEnoughIsLeft() throws Exception {
        target("2026-12-20", 2000, shares(20, 30, 40, 10), "\"weekendExtraPercent\":20").andExpect(status().isOk());
        olderTarget("2026-12-20", 1900).andExpect(jsonPath("$.energyKcal").value(1900))
                .andExpect(jsonPath("$.mealShares.dinner").value(40)).andExpect(jsonPath("$.weekendExtraPercent").value(20));
        olderTarget("2026-12-22", 1210).andExpect(status().isOk())
                .andExpect(jsonPath("$.mealShares.dinner").value(40)).andExpect(jsonPath("$.weekendExtraPercent").value(0));
        olderTarget("2026-12-01", 2000).andExpect(jsonPath("$.mealShares").value(nullValue()));
        target("2026-12-20", 1900).andExpect(jsonPath("$.mealShares").value(nullValue()));
    }

    @Test
    void statisticsAddUpWhatIsKnown_andSayForHowMuch() throws Exception {
        save(UUID.randomUUID().toString(), entry(DAY, "Oats", 300));
        save(UUID.randomUUID().toString(), entry(DAY, "Oats", 200));
        save(UUID.randomUUID().toString(), "{\"day\":\"2026-12-27\",\"meal\":\"DINNER\",\"name\":\"Canteen\",\"nutrients\":{\"energyKcal\":700}}");

        mockMvc.perform(get(BASE + "/statistics?from=2026-12-22&to=" + DAY).with(user(anna))).andExpect(status().isOk())
                .andExpect(jsonPath("$.days.length()").value(2))
                .andExpect(jsonPath("$.days[0].nutrients.fibre").value(nullValue()))
                .andExpect(jsonPath("$.days[1].nutrients.energyKcal").value(500.0))
                .andExpect(jsonPath("$.days[1].nutrients.fibre").value(4.0))
                .andExpect(jsonPath("$.days[1].knownForKcal.fibre").value(500.0))
                .andExpect(jsonPath("$.sources[?(@.last.name=='Oats')].times").value(2));
        mockMvc.perform(get(BASE + "/statistics?from=2020-01-01&to=" + DAY).with(user(anna))).andExpect(status().isBadRequest());
    }

    @Test
    void whatSomebodyOftenHasComesFirst_asTheyHadItLast() throws Exception {
        save(UUID.randomUUID().toString(), entry("2026-12-25", "Banana", 100));
        save(UUID.randomUUID().toString(), entry("2026-12-26", "banana", 120));
        save(UUID.randomUUID().toString(), entry("2026-12-27", "Oats", 220));
        save(UUID.randomUUID().toString(), entry("2026-01-01", "Goose", 900));
        mockMvc.perform(get(BASE + "/often?today=" + DAY).with(user(anna))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].times").value(2))
                .andExpect(jsonPath("$[0].last.nutrients.energyKcal").value(120.0));
    }

    @Test
    void theExportHoldsEverything_andRunsNoFormula() throws Exception {
        save(UUID.randomUUID().toString(), entry(DAY, "=HYPERLINK(1)", 100));
        save(UUID.randomUUID().toString(), entry("2026-12-27", "Bread, \\\"dark\\\"", 200, "\"amount\":50", "\"unit\":\"GRAM\""));
        mockMvc.perform(get(BASE + "/export").with(user(anna))).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("2026-12-27,LUNCH,\"Bread, \"\"dark\"\"\",50.0,GRAM,200.0,,,,,2.0,,\r\n")))
                .andExpect(content().string(containsString("\"'=HYPERLINK(1)\"")));
    }

    @Test
    void deletingTheDiaryLeavesNothing_andNeitherDoesDeletingTheAccount() throws Exception {
        save(UUID.randomUUID().toString(), entry(DAY, "Banana", 112));
        target("2026-12-01", 2000);
        mockMvc.perform(delete(BASE).with(user(anna))).andExpect(status().isNoContent());
        days(anna).andExpect(jsonPath("$.entries").isEmpty()).andExpect(jsonPath("$.targets").isEmpty());

        save(UUID.randomUUID().toString(), entry(DAY, "Banana", 112));
        var user = userRepository.findByEmailAddress(anna);
        userService.deleteUser(user, false);
        assertTrue(entryRepository.findAllByUserIdOrderByEatenOnAscCreatedOnAsc(user.getUserId()).isEmpty());
    }

    @Test
    void theAuditLogSaysThatSomethingChanged_neverWhatWasEaten() throws Exception {
        var id = UUID.randomUUID().toString();
        save(id, entry(DAY, "Banana", 112));
        var logged = auditLog.findAll().stream().filter(entry -> id.equals(entry.getTargetId())).findFirst().orElseThrow();
        assertEquals(AuditAction.DIARY_ENTRY_SAVED, logged.getAction());
        assertFalse(logged.toString().contains("Banana") || logged.toString().contains("112"));
    }

    private ResultActions save(String id, String body) throws Exception {
        return send(mockMvc, anna, put(BASE + "/entries/" + id), body);
    }

    private ResultActions remove(String id, String keeper) throws Exception {
        return mockMvc.perform(delete(BASE + "/entries/" + id).with(user(keeper)));
    }

    private ResultActions days(String keeper) throws Exception {
        return mockMvc.perform(get(BASE + "/days?from=2026-12-20&to=2026-12-31").with(user(keeper)));
    }

    private static String shares(int breakfast, int lunch, int dinner, int snack) {
        return "\"mealShares\":{\"breakfast\":%d,\"lunch\":%d,\"dinner\":%d,\"snack\":%d}".formatted(breakfast, lunch, dinner, snack);
    }

    private ResultActions olderTarget(String from, int kcal) throws Exception {
        return send(mockMvc, anna, put(BASE + "/targets/current").header(ApiLevel.HEADER, ApiLevel.L8),
                "{\"validFrom\":\"" + from + "\",\"energyKcal\":" + kcal + "}");
    }

    private ResultActions target(String from, int kcal, String... fields) throws Exception {
        var given = Stream.concat(Stream.of("\"validFrom\":\"" + from + "\"", "\"energyKcal\":" + kcal), Stream.of(fields));
        return send(mockMvc, anna, put(BASE + "/targets/current"), given.collect(Collectors.joining(",", "{", "}")));
    }
}
