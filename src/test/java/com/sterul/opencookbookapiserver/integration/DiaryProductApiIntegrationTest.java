package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestAccounts.operator;
import static com.sterul.opencookbookapiserver.integration.TestDiary.BASE;
import static com.sterul.opencookbookapiserver.integration.TestDiary.send;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.entities.diary.DiaryProduct;
import com.sterul.opencookbookapiserver.repositories.CatalogueFoodRepository;
import com.sterul.opencookbookapiserver.repositories.DiaryProductRepository;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

/** Barcodes: who sees an entry, and when everybody does. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class DiaryProductApiIntegrationTest extends IntegrationTestBase {

    private static final String FOODS = BASE + "/foods";
    private static final String ADMIN = "/api/v1/admin/diary-foods";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CatalogueFoodRepository foodRepository;
    @Autowired
    private DiaryProductRepository diaryFoods;
    @Autowired
    private FeatureReleaseRepository releases;

    private String anna;
    private String bert;
    private String cleo;
    private String dora;
    private RequestPostProcessor admin;
    private String barcode;

    @BeforeEach
    void setUp() throws Exception {
        diaryFoods.deleteAll();
        TestDiary.releaseToEverybody(releases);
        admin = operator(TestInstance.setUp(userRepository).getEmailAddress());
        anna = TestDiary.keeper(userRepository, "anna");
        bert = TestDiary.keeper(userRepository, "bert");
        cleo = TestDiary.keeper(userRepository, "cleo");
        dora = TestDiary.keeper(userRepository, "dora");
        barcode = "4006381333931";
        confirmations(3);
    }

    @Test
    void aNewProductIsSeenByItsHouseholdOnly() throws Exception {
        scan(anna).andExpect(status().isNotFound());
        enter(anna, muesli("Crunchy muesli", 448, 16)).andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("MINE"));
        TestHouseholds.join(mockMvc, TestHouseholds.start(mockMvc, anna, "Home"), anna, bert);

        scan(bert).andExpect(status().isOk()).andExpect(jsonPath("$.origin").value("HOUSEHOLD"));
        scan(cleo).andExpect(status().isNotFound());
        search(bert, "MUESLI").andExpect(jsonPath("$.products[0].name").value("Crunchy muesli"));
        search(cleo, "muesli").andExpect(jsonPath("$.products").isEmpty());
        search(anna, "%").andExpect(jsonPath("$.products").isEmpty());
    }

    @Test
    void threeHouseholdsAgreeing_makeItEverybodys() throws Exception {
        var entryId = UUID.randomUUID().toString();
        var id = JsonPath.<Integer>read(enter(anna, muesli("Crunchy muesli with nuts", 448, 16))
                .andReturn().getResponse().getContentAsString(), "$.diaryFoodId");
        send(mockMvc, anna, put(BASE + "/entries/" + entryId), TestDiary.entry("2026-12-28", "Muesli", 200, "\"diaryFoodId\":" + id));
        enter(bert, muesli("Crunchy Muesli", 449, 16));
        scan(dora).andExpect(status().isNotFound());
        enter(cleo, muesli("Crunchy muesli with nuts", 448, 16)).andExpect(jsonPath("$.origin").value("EVERYBODY"));

        scan(dora).andExpect(status().isOk()).andExpect(jsonPath("$.origin").value("EVERYBODY"))
                .andExpect(jsonPath("$.name").value("Crunchy muesli with nuts"));
        assertEquals(1, diaryFoods.findAllByGtin(barcode).size(), "the entries that agreed are gone");
        mockMvc.perform(get(BASE + "/days?from=2026-12-28&to=2026-12-28").with(user(anna)))
                .andExpect(jsonPath("$.entries[0].diaryFoodId").isNumber());
    }

    @Test
    void deletingAnAccountKeepsWhatEverybodySees_andOnlyThat() throws Exception {
        for (var keeper : List.of(anna, bert, cleo)) {
            enter(keeper, muesli("Muesli", 448, 16));
        }
        enter(anna, muesli("Muesli", 430, 14)).andExpect(jsonPath("$.origin").value("MINE"));
        for (var keeper : List.of(anna, bert, cleo)) {
            mockMvc.perform(delete("/api/v1/users/self").with(user(keeper))).andExpect(status().isOk());
        }

        scan(dora).andExpect(status().isOk()).andExpect(jsonPath("$.nutrients.fat").value(16.0));
        assertEquals(1, diaryFoods.findAllByGtin(barcode).size());
    }

    @Test
    void oneHouseholdCountsOnce_andATypoDoesNotCount() throws Exception {
        TestHouseholds.join(mockMvc, TestHouseholds.start(mockMvc, anna, "Home"), anna, bert);
        enter(anna, muesli("Muesli", 448, 16));
        enter(bert, muesli("Muesli", 448, 16));
        enter(cleo, muesli("Muesli", 448, 16));
        scan(dora).andExpect(status().isNotFound());
        enter(dora, muesli("Muesli", 448, 61));
        assertTrue(diaryFoods.findAllByGtin(barcode).stream().noneMatch(DiaryProduct::isShared));
        enter(dora, muesli("Muesli", 448, 16)).andExpect(jsonPath("$.origin").value("EVERYBODY"));
    }

    @Test
    void differentNamesAreForTheAdministrator() throws Exception {
        enter(anna, muesli("Muesli", 448, 16));
        enter(bert, muesli("Muesli", 448, 16));
        enter(cleo, muesli("Dog biscuits", 448, 16)).andExpect(jsonPath("$.origin").value("MINE"));
        var product = mockMvc.perform(get(ADMIN).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.products[0].progress").value("DIFFERENT_NAMES"))
                .andExpect(jsonPath("$.products[0].households").value(3))
                .andExpect(content().string(not(containsString("@example.com"))))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post(ADMIN + "/" + JsonPath.read(product, "$.products[0].id") + "/share").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.products[0].progress").value("SHARED"));
        scan(dora).andExpect(status().isOk());
    }

    @Test
    void linksAgreeWithLinksOnly() throws Exception {
        var milk = TestCatalogue.food(foodRepository, "milk-" + UUID.randomUUID(), 66, null, TestCatalogue.name("en", "Whole milk " + UUID.randomUUID()));
        milk.setDensityGPerMl(1.03f);
        foodRepository.save(milk);
        var linked = "{\"name\":\"Fresh whole milk\",\"unit\":\"MILLILITRE\",\"catalogueFoodId\":" + milk.getId() + "}";
        enter(anna, linked).andExpect(jsonPath("$.nutrients.energyKcal").value(closeTo(67.98, 0.01)));
        enter(bert, linked);
        enter(cleo, muesli("Fresh whole milk", 66, 3)).andExpect(jsonPath("$.origin").value("MINE"));
        enter(dora, linked).andExpect(jsonPath("$.origin").value("EVERYBODY"));
    }

    @Test
    void loweringTheNumberSharesWhatWaits_andNewerEntriesReplaceTheSharedOne() throws Exception {
        enter(anna, muesli("Muesli", 448, 16));
        confirmations(1);
        scan(dora).andExpect(jsonPath("$.nutrients.fat").value(16.0));

        confirmations(2);
        enter(bert, muesli("Muesli", 430, 14)).andExpect(jsonPath("$.origin").value("MINE"));
        scan(dora).andExpect(jsonPath("$.nutrients.fat").value(16.0));
        enter(cleo, muesli("Muesli", 430, 14)).andExpect(jsonPath("$.origin").value("EVERYBODY"));
        scan(dora).andExpect(jsonPath("$.nutrients.fat").value(14.0));
        assertEquals(1, diaryFoods.findAllByGtin(barcode).size());
    }

    @Test
    void whatNoLabelCanSayIsRefused() throws Exception {
        enter(anna, label("Muesli", 950, 16, 2, 62, 14)).andExpect(status().isBadRequest());
        enter(anna, label("Muesli", 448, 16, 17, 62, 14)).andExpect(status().isBadRequest());
        enter(anna, label("Muesli", 448, 16, 2, 62, 63)).andExpect(status().isBadRequest());
        enter(anna, label("Muesli", 448, 46, 2, 62, 14)).andExpect(status().isBadRequest());
        enter(anna, "{\"name\":\"Muesli\",\"unit\":\"GRAM\"}").andExpect(status().isBadRequest());
        barcode = "4006381333932";
        enter(anna, muesli("Muesli", 448, 16)).andExpect(status().isBadRequest());
        barcode = "2012345678903";
        enter(anna, muesli("Cheese", 448, 16)).andExpect(jsonPath("$.code").value("SHOP_BARCODE"));
    }

    @Test
    void ownFoodsAreTheirs() throws Exception {
        var id = JsonPath.<Integer>read(send(mockMvc, anna, post(FOODS), muesli("Protein balls", 400, 16))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.diaryFoodId");
        send(mockMvc, bert, put(FOODS + "/" + id), muesli("Mine", 400, 16)).andExpect(status().isNotFound());
        mockMvc.perform(delete(FOODS + "/" + id).with(user(bert))).andExpect(status().isNotFound());
        send(mockMvc, anna, put(FOODS + "/" + id), muesli("Better balls", 400, 16)).andExpect(status().isOk());
        mockMvc.perform(get(FOODS + "/mine").with(user(anna))).andExpect(jsonPath("$[0].name").value("Better balls"));
        mockMvc.perform(delete(FOODS + "/" + id).with(user(anna))).andExpect(status().isNoContent());
        mockMvc.perform(get(FOODS + "/mine").with(user(anna))).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aBrandIsApartFromTheName_andFoundWithIt() throws Exception {
        enter(anna, branded("Oatly", "Oat drink")).andExpect(jsonPath("$.brand").value("Oatly")).andExpect(jsonPath("$.name").value("Oat drink"));
        search(anna, "oatly oat").andExpect(jsonPath("$.products[0].name").value("Oat drink"));
        enter(bert, muesli("Oatly oat drink", 448, 16));
        enter(cleo, branded("Oatly", "Oat drink")).andExpect(jsonPath("$.origin").value("EVERYBODY"))
                .andExpect(jsonPath("$.brand").value("Oatly"));
    }

    @Test
    void aBrandIsSuggestedToEverybody_onceEnoughHouseholdsEnteredIt() throws Exception {
        for (var entered : List.of(List.of(anna, "4006381333931", "Dr. Oetker"), List.of(bert, "4000417025005", "Dr. Oetker"))) {
            barcode = entered.get(1);
            enter(entered.getFirst(), branded(entered.getLast(), "Pizza")).andExpect(status().isOk());
        }
        brands(anna, "oetk").andExpect(jsonPath("$[0]").value("Dr. Oetker"));
        brands(dora, "oetk").andExpect(jsonPath("$").isEmpty());
        barcode = "5449000000996";
        enter(cleo, branded("dr oetker", "Pudding")).andExpect(status().isOk());
        brands(dora, "oetk").andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0]").value("Dr. Oetker"));
    }

    @Test
    void aBrandReachesASharedProductWithoutOne_onceEnoughHouseholdsSayIt() throws Exception {
        for (var keeper : List.of(anna, bert, cleo)) {
            enter(keeper, muesli("Oat drink", 448, 16));
        }
        enter(anna, branded("Oatly", "Oat drink")).andExpect(jsonPath("$.origin").value("MINE"))
                .andExpect(jsonPath("$.brand").value("Oatly"));
        enter(bert, branded("Oatly", "Oat drink"));
        scan(dora).andExpect(jsonPath("$.brand").value(nullValue()));
        enter(cleo, branded("Oatly", "Oat drink")).andExpect(jsonPath("$.origin").value("EVERYBODY"));
        scan(dora).andExpect(jsonPath("$.brand").value("Oatly"));
    }

    @Test
    void olderAppsKeepTheBrand() throws Exception {
        var id = JsonPath.<Integer>read(enter(anna, branded("Oatly", "Oat drink"))
                .andReturn().getResponse().getContentAsString(), "$.diaryFoodId");
        for (var request : List.of(put(FOODS + "/barcode/" + barcode), put(FOODS + "/" + id))) {
            send(mockMvc, anna, request.header(ApiLevel.HEADER, ApiLevel.L8), muesli("Oat drink 1 l", 448, 16))
                    .andExpect(jsonPath("$.name").value("Oat drink 1 l")).andExpect(jsonPath("$.brand").value("Oatly"));
        }
        confirmations(1);
        send(mockMvc, bert, put(FOODS + "/barcode/" + barcode).header(ApiLevel.HEADER, ApiLevel.L8), muesli("Oat drink", 430, 14))
                .andExpect(jsonPath("$.nutrients.fat").value(14.0)).andExpect(jsonPath("$.brand").value("Oatly"));
        enter(anna, muesli("Oat drink", 448, 14)).andExpect(jsonPath("$.brand").value(nullValue()));
    }

    @Test
    void onlyOlderAppsSayThePackageWithTheProduct() throws Exception {
        var byBarcode = put(FOODS + "/barcode/" + barcode);
        var id = idOf(send(mockMvc, anna, byBarcode.header(ApiLevel.HEADER, ApiLevel.L10), packed(400, "GRAM")).andExpect(jsonPath("$.packageSize").value(400.0)));
        enter(anna, packed(300, "GRAM")).andExpect(jsonPath("$.packageSize").value(400.0));
        resize(anna, id, 200, "PIECE", 12.5);
        send(mockMvc, anna, byBarcode, packed(250, "GRAM")).andExpect(jsonPath("$.packageSize").value(250.0)).andExpect(jsonPath("$.portion.amount").value(12.5));

        send(mockMvc, anna, put(FOODS + "/" + id + "/sizes"), "{\"packageSize\":200,\"portion\":{\"kind\":\"PACKAGE\"}}").andExpect(status().isOk());
        send(mockMvc, anna, byBarcode, muesli("Oat cookies", 448, 16)).andExpect(jsonPath("$.packageSize").value(nullValue()))
                .andExpect(jsonPath("$.portion").value(nullValue()));
    }

    @Test
    void sizesAreForgottenWithTheirUnit() throws Exception {
        resize(anna, idOf(enter(anna, muesli("Oat drink", 448, 16))), 200, "PIECE", 12.5);
        enter(anna, packed(200, "MILLILITRE")).andExpect(jsonPath("$.packageSize").value(nullValue())).andExpect(jsonPath("$.portion").value(nullValue()));
    }

    @Test
    void aSizeCountsForTheHousehold_whoeverEnteredTheProduct() throws Exception {
        var id = idOf(enter(anna, muesli("Oat cookies", 448, 16)).andExpect(jsonPath("$.portion").value(nullValue())));
        resize(cleo, id, 200, "PIECE", 12.5).andExpect(status().isNotFound());
        TestHouseholds.join(mockMvc, TestHouseholds.start(mockMvc, anna, "Home"), anna, bert);

        resize(bert, id, 200, "PIECE", 12.5).andExpect(status().isOk()).andExpect(jsonPath("$.diaryFoodId").value(id));
        scan(anna).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.packageSize").value(200.0))
                .andExpect(jsonPath("$.portion.kind").value("PIECE")).andExpect(jsonPath("$.portion.amount").value(12.5));
        mockMvc.perform(get(FOODS + "/" + id).with(user(bert))).andExpect(jsonPath("$.portion.amount").value(12.5));
        mockMvc.perform(get(FOODS + "/" + id).with(user(cleo))).andExpect(status().isNotFound());

        // The form of a product knows no portions.
        enter(anna, muesli("Oat cookies with nuts", 448, 16)).andExpect(jsonPath("$.portion.amount").value(12.5));
        enter(bert, muesli("Oat cookies", 440, 16)).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.portion.amount").value(12.5));
    }

    @Test
    void aSizeOfASharedProductIsTheirOwn_untilEnoughHouseholdsSayTheSame() throws Exception {
        enter(anna, muesli("Oat cookies", 448, 16));
        resize(anna, idOf(scan(anna)), 200, "PIECE", 12);
        enter(bert, muesli("Oat cookies", 448, 16));
        enter(cleo, muesli("Oat cookies", 448, 16)).andExpect(jsonPath("$.origin").value("EVERYBODY"));
        scan(anna).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.portion.amount").value(12.0));
        var shared = idOf(scan(dora).andExpect(jsonPath("$.portion").value(nullValue())).andExpect(jsonPath("$.packageSize").value(nullValue())));

        resize(bert, shared, 200, "PIECE", 12.5).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.name").value("Oat cookies"));
        resize(cleo, shared, 200, "PIECE", 12.5);
        // Three say 200 g for the package, but only two say 12.5 g for a piece.
        scan(dora).andExpect(jsonPath("$.packageSize").value(200.0)).andExpect(jsonPath("$.portion").value(nullValue()));
        mockMvc.perform(get(ADMIN).with(admin)).andExpect(content().string(not(containsString("DIFFERENT_NAMES"))));

        resize(dora, shared, 200, "PIECE", 12.5).andExpect(jsonPath("$.origin").value("EVERYBODY"));
        scan(bert).andExpect(jsonPath("$.origin").value("EVERYBODY")).andExpect(jsonPath("$.portion.amount").value(12.5));
        scan(anna).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.portion.amount").value(12.0));
        assertEquals(2, diaryFoods.findAllByGtin(barcode).size());

        send(mockMvc, dora, put(FOODS + "/" + shared + "/sizes"), "{\"packageSize\":200,\"portion\":{\"kind\":\"WEIGHED\"}}")
                .andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.portion.kind").value("WEIGHED"));
        scan(bert).andExpect(jsonPath("$.portion.kind").value("PIECE"));
    }

    @Test
    void anAdministratorSharesTheSizesToo() throws Exception {
        var id = idOf(enter(anna, muesli("Oat cookies", 448, 16)));
        resize(anna, id, 200, "PIECE", 12.5);
        mockMvc.perform(post(ADMIN + "/" + id + "/share").with(admin)).andExpect(status().isOk());
        scan(dora).andExpect(jsonPath("$.origin").value("EVERYBODY")).andExpect(jsonPath("$.portion.amount").value(12.5));
        assertEquals(1, diaryFoods.findAllByGtin(barcode).size());
    }

    @Test
    void anAdministratorCorrectsTheSizesOfASharedProduct() throws Exception {
        confirmations(1);
        var id = idOf(enter(anna, muesli("Oat cookies", 448, 16)));
        resize(anna, id, 200, "PIECE", 125);
        confirmations(3);
        resize(bert, id, 200, "PIECE", 12.5).andExpect(jsonPath("$.origin").value("MINE"));
        resize(cleo, id, 200, "PIECE", 12);

        var sizes = put(ADMIN + "/" + id + "/sizes").with(admin).contentType(MediaType.APPLICATION_JSON);
        mockMvc.perform(sizes.content("{\"packageSize\":200,\"portion\":{\"kind\":\"PIECE\",\"amount\":12.5}}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.products[?(@.progress == 'SHARED')].portion.amount").value(12.5));
        scan(dora).andExpect(jsonPath("$.portion.amount").value(12.5));
        // Bert said the same, so his entry is no longer needed.
        scan(bert).andExpect(jsonPath("$.origin").value("EVERYBODY"));
        scan(cleo).andExpect(jsonPath("$.origin").value("MINE")).andExpect(jsonPath("$.portion.amount").value(12.0));

        mockMvc.perform(sizes.content("{}")).andExpect(status().isOk());
        scan(dora).andExpect(jsonPath("$.portion").value(nullValue())).andExpect(jsonPath("$.packageSize").value(nullValue()));
    }

    @Test
    void aCorrectionLasts_thoughHouseholdsKeptTheOldSizeWithOneOfTheirOwn() throws Exception {
        for (var keeper : List.of(anna, bert, cleo)) {
            resize(keeper, idOf(enter(keeper, muesli("Oat cookies", 448, 16))), 200, "PIECE", 125);
        }
        var shared = idOf(scan(dora).andExpect(jsonPath("$.portion.amount").value(125.0)));
        // Each says something else about the package, and nothing about a piece.
        resize(anna, shared, 201, "PIECE", 125);
        resize(bert, shared, 202, "PIECE", 125);
        resize(cleo, shared, 203, "PIECE", 125);

        mockMvc.perform(put(ADMIN + "/" + shared + "/sizes").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"packageSize\":200}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.products[?(@.progress == 'WAITING')].households").value(contains(1, 1, 1)))
                .andExpect(jsonPath("$.products[?(@.progress == 'WAITING')].packageSize").value(containsInAnyOrder(201.0, 202.0, 203.0)));
        scan(anna).andExpect(jsonPath("$.packageSize").value(201.0)).andExpect(jsonPath("$.portion").value(nullValue()));
        enter(bert, muesli("Oat cookies", 448, 16));
        scan(dora).andExpect(jsonPath("$.packageSize").value(200.0)).andExpect(jsonPath("$.portion").value(nullValue()));
    }

    @Test
    void anAdministratorDeletesASharedProduct_butNobodysOwn() throws Exception {
        confirmations(1);
        var id = idOf(enter(anna, muesli("Oat cookies", 448, 16)));
        confirmations(3);
        eat(anna, "2026-12-27", "\"diaryFoodId\":" + id + ",\"amount\":30,\"unit\":\"GRAM\"").andExpect(status().isOk());
        var own = idOf(resize(bert, id, 200, "PIECE", 12.5));

        for (var refused : List.of(delete(ADMIN + "/" + own), put(ADMIN + "/" + own + "/sizes").contentType(MediaType.APPLICATION_JSON).content("{}"))) {
            mockMvc.perform(refused.with(admin)).andExpect(status().isNotFound());
        }
        mockMvc.perform(delete(ADMIN + "/" + id).with(user(anna))).andExpect(status().isForbidden());
        mockMvc.perform(delete(ADMIN + "/" + id).with(admin)).andExpect(status().isOk());
        scan(dora).andExpect(status().isNotFound());
        scan(bert).andExpect(jsonPath("$.origin").value("MINE"));
        mockMvc.perform(get(BASE + "/days").param("from", "2026-12-27").param("to", "2026-12-27").with(user(anna)))
                .andExpect(jsonPath("$.entries[0].name").value("Cookies")).andExpect(jsonPath("$.entries[0].diaryFoodId").value(nullValue()));
    }

    @Test
    void sizesThatSayNothingAreRefused() throws Exception {
        var sizes = put(FOODS + "/" + idOf(enter(anna, muesli("Oat cookies", 448, 16))) + "/sizes");
        for (var body : List.of("{\"portion\":{\"kind\":\"PIECE\"}}", "{\"portion\":{\"kind\":\"PIECE\",\"amount\":0}}",
                "{\"portion\":{\"amount\":5}}", "{\"portion\":{\"kind\":\"PACKAGE\"}}",
                "{\"packageSize\":200,\"portion\":{\"kind\":\"PACKAGE\",\"amount\":200}}", "{\"packageSize\":-1}")) {
            send(mockMvc, anna, sizes, body).andExpect(status().isBadRequest());
        }
        send(mockMvc, anna, sizes, "{\"packageSize\":200,\"portion\":{\"kind\":\"PACKAGE\"}}").andExpect(status().isOk());
        send(mockMvc, anna, sizes, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.portion").value(nullValue()))
                .andExpect(jsonPath("$.packageSize").value(nullValue()));
    }

    @Test
    void whatWasWeighedLastIsOfferedAgain_unlessItWasCounted() throws Exception {
        var id = idOf(enter(anna, muesli("Oat cookies", 448, 16)).andExpect(jsonPath("$.lastAmount").value(nullValue())));
        eat(anna, "2026-12-27", "\"diaryFoodId\":" + id + ",\"amount\":30,\"unit\":\"GRAM\"").andExpect(status().isOk());
        eat(anna, "2026-12-20", "\"diaryFoodId\":" + id + ",\"amount\":70,\"unit\":\"GRAM\"");
        scan(anna).andExpect(jsonPath("$.lastAmount").value(30.0));
        search(anna, "cookies").andExpect(jsonPath("$.products[0].lastAmount").value(30.0));
        mockMvc.perform(get(FOODS + "/mine").with(user(anna))).andExpect(jsonPath("$[0].lastAmount").value(30.0));

        eat(anna, "2026-12-28", "\"diaryFoodId\":" + id + ",\"amount\":37.5,\"unit\":\"GRAM\",\"count\":3,\"countedAs\":\"PIECE\"")
                .andExpect(jsonPath("$.count").value(3.0)).andExpect(jsonPath("$.countedAs").value("PIECE"));
        scan(anna).andExpect(jsonPath("$.lastAmount").value(nullValue()));
        eat(anna, "2026-12-28", "\"count\":3").andExpect(status().isBadRequest());
        eat(anna, "2026-12-28", "\"amount\":3,\"unit\":\"GRAM\",\"count\":3,\"countedAs\":\"WEIGHED\"").andExpect(status().isBadRequest());
    }

    @Test
    void olderAppsKeepTheCount_asLongAsTheAmountStays() throws Exception {
        var entry = put(BASE + "/entries/" + UUID.randomUUID());
        var count = "\"unit\":\"GRAM\",\"count\":3,\"countedAs\":\"PIECE\"";
        send(mockMvc, anna, entry, TestDiary.entry("2026-12-28", "Cookies", 100, "\"amount\":37.5", count)).andExpect(status().isOk());
        entry.header(ApiLevel.HEADER, ApiLevel.L10);
        send(mockMvc, anna, entry, TestDiary.entry("2026-12-27", "Cookies", 100, "\"amount\":37.5", count))
                .andExpect(jsonPath("$.count").value(3.0)).andExpect(jsonPath("$.countedAs").value("PIECE"));
        // They send the count back even with another amount.
        for (var changed : List.of(entry, put(BASE + "/entries/" + UUID.randomUUID()).header(ApiLevel.HEADER, ApiLevel.L10))) {
            send(mockMvc, anna, changed, TestDiary.entry("2026-12-27", "Cookies", 100, "\"amount\":50", count)).andExpect(jsonPath("$.amount").value(50.0))
                    .andExpect(jsonPath("$.count").value(nullValue())).andExpect(jsonPath("$.countedAs").value(nullValue()));
        }
    }

    private static String packed(int packageSize, String unit) {
        return muesli("Oat cookies", 448, 16).replace("\"unit\":\"GRAM\"", "\"unit\":\"" + unit + "\",\"packageSize\":" + packageSize);
    }

    private ResultActions eat(String keeper, String day, String more) throws Exception {
        return send(mockMvc, keeper, put(BASE + "/entries/" + UUID.randomUUID()), TestDiary.entry(day, "Cookies", 100, more));
    }

    private ResultActions resize(String keeper, int id, int packageSize, String kind, double amount) throws Exception {
        return send(mockMvc, keeper, put(FOODS + "/" + id + "/sizes"),
                "{\"packageSize\":" + packageSize + ",\"portion\":{\"kind\":\"" + kind + "\",\"amount\":" + amount + "}}");
    }

    private static int idOf(ResultActions product) throws Exception {
        return JsonPath.<Integer>read(product.andReturn().getResponse().getContentAsString(), "$.diaryFoodId");
    }

    private ResultActions brands(String keeper, String query) throws Exception {
        return mockMvc.perform(get(FOODS + "/brands").param("query", query).with(user(keeper))).andExpect(status().isOk());
    }

    private static String branded(String brand, String name) {
        return muesli(name, 448, 16).replaceFirst("\\{", "{\"brand\":\"" + brand + "\",");
    }

    private ResultActions scan(String keeper) throws Exception {
        return mockMvc.perform(get(FOODS + "/barcode/" + barcode).with(user(keeper)));
    }

    private ResultActions enter(String keeper, String body) throws Exception {
        return send(mockMvc, keeper, put(FOODS + "/barcode/" + barcode), body);
    }

    private ResultActions search(String keeper, String query) throws Exception {
        return mockMvc.perform(get(FOODS).param("query", query).with(user(keeper))).andExpect(status().isOk());
    }

    private void confirmations(int households) throws Exception {
        mockMvc.perform(put(ADMIN + "/confirmations").with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"households\":" + households + "}")).andExpect(status().isOk());
    }

    private static String muesli(String name, float kcal, float fat) {
        return label(name, kcal, fat, Math.min(fat, 2), 20, 14);
    }

    private static String label(String name, float kcal, float fat, float saturates, float carbohydrates, float sugar) {
        return ("{\"name\":\"%s\",\"unit\":\"GRAM\",\"nutrients\":{\"energyKcal\":%s,\"fat\":%s,\"saturatedFat\":%s,"
                + "\"carbohydrates\":%s,\"sugar\":%s,\"protein\":10,\"salt\":0.35}}")
                .formatted(name, kcal, fat, saturates, carbohydrates, sugar);
    }
}
