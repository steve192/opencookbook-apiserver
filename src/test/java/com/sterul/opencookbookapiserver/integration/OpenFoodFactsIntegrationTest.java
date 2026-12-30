package com.sterul.opencookbookapiserver.integration;

import static com.sterul.opencookbookapiserver.integration.TestAccounts.operator;
import static com.sterul.opencookbookapiserver.integration.TestDiary.BASE;
import static com.sterul.opencookbookapiserver.integration.TestDiary.send;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.repositories.FeatureReleaseRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsUpdater;
import com.sun.net.httpserver.HttpServer;

/** Products of Open Food Facts beside our own: offered with them, and never mixed into them. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "opencookbook.open-food-facts.enabled=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class OpenFoodFactsIntegrationTest extends IntegrationTestBase {

    private static final String DOWNLOADS = "/api/v1/admin/downloads";
    private static final String MUESLI = "4006381333931";
    private static final String DRINK = "4012345678901";
    private static final String MUESLI_LINE = """
            {"barcode":"4006381333931","name":"Müsli \\"Früchte\\", süß","brand":"Example Mill","unit":"g","packageSize":500,"servingKind":"piece","servingSize":12.5,"scans":7,\
            "energyKcal":372,"fat":7,"saturatedFat":1.3,"carbohydrates":58.7,"sugar":0.7,"fibre":10,"protein":13.5,"salt":0.02}""";
    private static final String DRINK_LINE = """
            {"barcode":"4012345678901","name":"Muesli drink","unit":"ml","scans":90,"energyKcal":45,"fat":1,"carbohydrates":7,"protein":1}""";
    private static final Map<String, byte[]> OFFERED = new ConcurrentHashMap<>();
    private static final List<String> DOWNLOADED = new CopyOnWriteArrayList<>();
    private static final HttpServer SOURCE = startSource();

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private FeatureReleaseRepository releases;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OpenFoodFactsUpdater updater;
    @Autowired
    private OpencookbookConfiguration configuration;
    @Autowired
    private DataSource dataSource;

    private String anna;

    @DynamicPropertySource
    static void source(DynamicPropertyRegistry registry) {
        registry.add("opencookbook.open-food-facts.source-url", () -> "http://localhost:" + SOURCE.getAddress().getPort());
    }

    private static HttpServer startSource() {
        try {
            var source = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            source.createContext("/", exchange -> {
                DOWNLOADED.add(exchange.getRequestURI().getPath());
                var content = OFFERED.get(exchange.getRequestURI().getPath());
                exchange.sendResponseHeaders(content == null ? 404 : 200, content == null ? -1 : content.length);
                if (content != null) {
                    exchange.getResponseBody().write(content);
                }
                exchange.close();
            });
            source.start();
            return source;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterAll
    static void stopSource() {
        SOURCE.stop(0);
    }

    @BeforeEach
    void setUp() throws Exception {
        TestDiary.releaseToEverybody(releases);
        anna = TestDiary.keeper(userRepository, "anna");
        configuration.getOpenFoodFacts().setEnabled(true);
        offer("2026-12-01", MUESLI_LINE, DRINK_LINE);
        updater.update();
    }

    @Test
    void aScanShowsBothSourcesSideBySide() throws Exception {
        scan(MUESLI).andExpect(status().isOk())
                .andExpect(jsonPath("$.own").value(nullValue()))
                .andExpect(jsonPath("$.openFoodFacts.origin").value("OPEN_FOOD_FACTS"))
                .andExpect(jsonPath("$.openFoodFacts.barcode").value(MUESLI))
                .andExpect(jsonPath("$.openFoodFacts.brand").value("Example Mill"))
                .andExpect(jsonPath("$.openFoodFacts.name").value("Müsli \"Früchte\", süß"))
                .andExpect(jsonPath("$.openFoodFacts.packageSize").value(500.0))
                .andExpect(jsonPath("$.openFoodFacts.unit").value("GRAM"))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.energyKcal").value(372.0))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.fat").value(7.0))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.saturatedFat").value(1.3))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.carbohydrates").value(58.7))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.sugar").value(0.7))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.fibre").value(10.0))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.protein").value(13.5))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.salt").value(0.02));
        send(mockMvc, anna, put(BASE + "/foods/barcode/" + MUESLI),
                "{\"name\":\"Mine\",\"unit\":\"GRAM\",\"nutrients\":{\"energyKcal\":370,\"fat\":7,\"saturatedFat\":1,"
                        + "\"carbohydrates\":59,\"sugar\":1,\"protein\":13,\"salt\":0}}").andExpect(status().isOk());
        scan(MUESLI).andExpect(jsonPath("$.own.name").value("Mine")).andExpect(jsonPath("$.own.nutrients.energyKcal").value(370.0))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.energyKcal").value(372.0));
        scan(DRINK).andExpect(jsonPath("$.openFoodFacts.unit").value("MILLILITRE"))
                .andExpect(jsonPath("$.openFoodFacts.brand").value(nullValue()))
                .andExpect(jsonPath("$.openFoodFacts.nutrients.salt").value(nullValue()));
        scan("4000417025005").andExpect(status().isOk()).andExpect(jsonPath("$.own").value(nullValue()))
                .andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
        scan("123").andExpect(status().isBadRequest());
    }

    @Test
    void theSearchFindsWordsByTheirStart_whateverTheAccents() throws Exception {
        search("mus").andExpect(jsonPath("$.openFoodFacts.length()").value(1))
                .andExpect(jsonPath("$.openFoodFacts[0].barcode").value(MUESLI))
                .andExpect(jsonPath("$.products").isEmpty());
        search("MILL frucht").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(MUESLI));
        search("mu").andExpect(jsonPath("$.openFoodFacts").isEmpty());
        search("mil fr").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(MUESLI));
        search("' & !:* |").andExpect(status().isOk()).andExpect(jsonPath("$.openFoodFacts").isEmpty());
        offer("2026-12-02", MUESLI_LINE.replace("Müsli", "Muesli"), DRINK_LINE.replace("Muesli drink", "Dr.Example Muesli/Kakao Œuf"));
        updater.update();
        search("oeuf").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(DRINK));
        search("œuf").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(DRINK));
        search("example kakao").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(DRINK));
        search("muesli").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(DRINK))
                .andExpect(jsonPath("$.openFoodFacts[1].barcode").value(MUESLI));
    }

    @Test
    void theInstanceSaysWhichDataItUsesAndWhereToGetIt() throws Exception {
        mockMvc.perform(get("/api/v1/instance"))
                .andExpect(jsonPath("$.openFoodFacts.exported").value("2026-12-01"))
                .andExpect(jsonPath("$.openFoodFacts.products").value(2))
                .andExpect(jsonPath("$.openFoodFacts.downloadUrl").value("https://example.com/data"));
    }

    @Test
    void newerDataReplacesTheOld_unlessItIsBroken() throws Exception {
        offer("2026-12-03", DRINK_LINE);
        OFFERED.compute("/products.json", (path, manifest) -> new String(manifest, StandardCharsets.UTF_8)
                .replace("downloadPage", "page").getBytes(StandardCharsets.UTF_8));
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.barcode").value(MUESLI));

        offer("2026-12-03", DRINK_LINE.replace("\"energyKcal\":45", "\"energyKcal\":46"));
        OFFERED.put("/data.gz", "cut off".getBytes(StandardCharsets.UTF_8));
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.barcode").value(MUESLI));

        offer("2026-12-03", DRINK_LINE, "{\"barcode\":");
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.barcode").value(MUESLI));
        assertThat(unfinishedTables()).isZero();

        offer("2026-12-03", DRINK_LINE.replace("\"energyKcal\":45", "\"energyKcal\":46"));
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
        scan(DRINK).andExpect(jsonPath("$.openFoodFacts.nutrients.energyKcal").value(46.0));
    }

    @Test
    void aFileThatCannotBeStoredIsNotDownloadedAgainAtOnce() throws Exception {
        offer("2026-12-04", DRINK_LINE, "{\"barcode\":");
        updater.update();
        DOWNLOADED.clear();

        updater.update();

        assertThat(DOWNLOADED).containsExactly("/products.json");
        offer("2026-12-05", DRINK_LINE);
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
    }

    @Test
    void anAdministratorFollowsAnUpdateAndTriesAFailedOneAgain() throws Exception {
        offer("2026-12-04", DRINK_LINE, "{\"barcode\":");
        updater.update();
        downloads().andExpect(jsonPath("$.openFoodFacts.exported").value("2026-12-01"))
                .andExpect(jsonPath("$.openFoodFacts.products").value(2))
                .andExpect(jsonPath("$.openFoodFacts.update.running").value(nullValue()))
                .andExpect(jsonPath("$.openFoodFacts.update.lastCheck.failure").isNotEmpty());
        updater.update();
        downloads().andExpect(jsonPath("$.openFoodFacts.update.lastCheck.failure").isNotEmpty());

        DOWNLOADED.clear();
        try (var backup = dataSource.getConnection()) {
            offer("2026-12-07", DRINK_LINE);
            backup.setAutoCommit(false);
            backup.createStatement().execute("LOCK TABLE open_food_facts_product IN ACCESS SHARE MODE");
            startUpdate();
            await().untilAsserted(() -> downloads()
                    .andExpect(jsonPath("$.openFoodFacts.update.running.step").value("STORING"))
                    .andExpect(jsonPath("$.openFoodFacts.update.running.done").value(1))
                    .andExpect(jsonPath("$.openFoodFacts.update.running.total").value(1)));
            startUpdate();
            backup.rollback();
        }
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> downloads()
                .andExpect(jsonPath("$.openFoodFacts.exported").value("2026-12-07"))
                .andExpect(jsonPath("$.openFoodFacts.update.running").value(nullValue()))
                .andExpect(jsonPath("$.openFoodFacts.update.lastCheck.failure").value(nullValue())));
        assertThat(DOWNLOADED).containsExactly("/products.json", "/data.gz");
        mockMvc.perform(get(DOWNLOADS).with(user(anna))).andExpect(status().isForbidden());
    }

    private ResultActions downloads() throws Exception {
        return mockMvc.perform(get(DOWNLOADS).with(operator("admin@example.com"))).andExpect(status().isOk());
    }

    private void startUpdate() throws Exception {
        mockMvc.perform(post(DOWNLOADS + "/open-food-facts").with(operator("admin@example.com"))).andExpect(status().isAccepted());
    }

    @Test
    void turnedOffNothingOfItIsLeft() throws Exception {
        jdbc.execute("CREATE TABLE open_food_facts_product_next (LIKE open_food_facts_product)");
        configuration.getOpenFoodFacts().setEnabled(false);
        scan(MUESLI).andExpect(status().isOk()).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
        search("muesli").andExpect(jsonPath("$.openFoodFacts").isEmpty());
        mockMvc.perform(get("/api/v1/instance")).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
        updater.update();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM open_food_facts_product", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM open_food_facts_release", Long.class)).isZero();
        assertThat(unfinishedTables()).isZero();
    }

    @Test
    void theSearchGoesOnWhileABackupHoldsTheTable() throws Exception {
        offer("2026-12-06", DRINK_LINE);
        var updating = new Thread(updater::update);
        try (var backup = dataSource.getConnection()) {
            backup.setAutoCommit(false);
            backup.createStatement().execute("LOCK TABLE open_food_facts_product IN ACCESS SHARE MODE");
            updating.start();
            updating.join(Duration.ofSeconds(3));
            assertThat(updating.isAlive()).isTrue();
            scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.barcode").value(MUESLI));
            backup.rollback();
        }
        updating.join();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
    }

    @Test
    void eatingOneNeverMakesItOneOfOurs() throws Exception {
        for (var day : new String[] {"2026-12-27", "2026-12-28"}) {
            send(mockMvc, anna, put(BASE + "/entries/" + UUID.randomUUID()),
                    TestDiary.entry(day, "Example Mill Müsli", 186, "\"openFoodFactsBarcode\":\"" + MUESLI + "\"")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.openFoodFactsBarcode").value(MUESLI));
        }
        mockMvc.perform(get(BASE + "/foods/barcode/" + MUESLI).with(user(anna))).andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/foods/brands?query=example").with(user(anna))).andExpect(jsonPath("$").isEmpty());
        search("example").andExpect(jsonPath("$.products").isEmpty());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM diary_food WHERE gtin = ? AND name <> 'Mine'", Long.class, MUESLI)).isZero();
    }

    @Test
    void theSearchListsWhatIsSoldWhereTheirLanguageIsSpokenFirst() throws Exception {
        offer("2026-12-05", MUESLI_LINE.replace("Müsli", "Muesli").replace("\"scans\":7", "\"scans\":7,\"countries\":[\"a, \\\"b\\\" {c}\\\\\",\"germany\"]"),
                DRINK_LINE.replace("\"scans\":90", "\"scans\":90,\"countries\":[\"france\"]"));
        updater.update();
        search("muesli").andExpect(jsonPath("$.openFoodFacts[0].barcode").value(MUESLI))
                .andExpect(jsonPath("$.openFoodFacts[1].barcode").value(DRINK));
    }

    @Test
    void noKeyConnectsTheTwoSources() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM pg_constraint
                WHERE contype = 'f' AND (conrelid::regclass::text LIKE 'open_food_facts%' OR confrelid::regclass::text LIKE 'open_food_facts%')""",
                Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_views WHERE definition LIKE '%open_food_facts%'", Long.class)).isZero();
    }

    @Test
    void aDishKeepsTheValuesOfTheProductItWasCookedWith() throws Exception {
        var dish = JsonPath.<Integer>read(send(mockMvc, anna, post(BASE + "/dishes"),
                "{\"title\":\"Porridge\",\"servings\":2,\"cookedOn\":\"2026-12-28\"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
        var line = BASE + "/dishes/" + dish + "/ingredients/" + UUID.randomUUID();
        send(mockMvc, anna, put(line), ingredient(200, MUESLI)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients[0].product.id").value(nullValue()))
                .andExpect(jsonPath("$.ingredients[0].product.openFoodFactsBarcode").value(MUESLI))
                .andExpect(jsonPath("$.ingredients[0].product.name").value("Example Mill Müsli \"Früchte\", süß"))
                .andExpect(jsonPath("$.nutrients.energyKcal").value(744.0));
        offer("2026-12-04", DRINK_LINE);
        updater.update();

        send(mockMvc, anna, put(line), ingredient(100, MUESLI)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nutrients.energyKcal").value(372.0));
        send(mockMvc, anna, put(line).header(ApiLevel.HEADER, ApiLevel.L10), ingredient(50, null)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nutrients.energyKcal").value(186.0));
        send(mockMvc, anna, put(line).header(ApiLevel.HEADER, ApiLevel.L10), ingredient(50, null).replace("Müsli", "Apple"))
                .andExpect(jsonPath("$.ingredients[0].product").value(nullValue()));
        send(mockMvc, anna, put(line), ingredient(50, null)).andExpect(jsonPath("$.ingredients[0].product").value(nullValue()));
        send(mockMvc, anna, put(line), ingredient(50, MUESLI)).andExpect(status().isNotFound());
        send(mockMvc, anna, put(line), ingredient(50, "1")).andExpect(status().isBadRequest());
    }

    @Test
    void whatItCallsAServingCanBeCounted() throws Exception {
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.portion.kind").value("PIECE"))
                .andExpect(jsonPath("$.openFoodFacts.portion.amount").value(12.5));
        scan(DRINK).andExpect(jsonPath("$.openFoodFacts.portion").value(nullValue()));
        send(mockMvc, anna, put(BASE + "/entries/" + UUID.randomUUID()), TestDiary.entry("2026-12-28", "Müsli", 186,
                "\"openFoodFactsBarcode\":\"" + MUESLI + "\"", "\"amount\":35", "\"unit\":\"GRAM\"")).andExpect(status().isOk());
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.lastAmount").value(35.0));

        var dish = JsonPath.<Integer>read(send(mockMvc, anna, post(BASE + "/dishes"),
                "{\"title\":\"Cake\",\"servings\":2,\"cookedOn\":\"2026-12-28\"}").andReturn().getResponse().getContentAsString(), "$.id");
        var line = BASE + "/dishes/" + dish + "/ingredients/" + UUID.randomUUID();
        send(mockMvc, anna, put(line), ingredient(8, MUESLI).replace("\"g\"", "\"Stück\"")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients[0].product.portion.amount").value(12.5))
                .andExpect(jsonPath("$.nutrients.energyKcal").value(372.0));
        offer("2026-12-06", DRINK_LINE);
        updater.update();
        send(mockMvc, anna, put(line), ingredient(16, MUESLI).replace("\"g\"", "\"Stück\"")).andExpect(jsonPath("$.nutrients.energyKcal").value(744.0));
    }

    @Test
    void aServingItCannotCountIsLeftOut() throws Exception {
        offer("2026-12-07", MUESLI_LINE.replace("\"piece\"", "\"spoon\""));
        updater.update();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts.name").isNotEmpty()).andExpect(jsonPath("$.openFoodFacts.portion").value(nullValue()));
    }

    @Test
    void aServerWaitsWhileAnotherOneLoads() throws Exception {
        offer("2026-12-08", DRINK_LINE);
        DOWNLOADED.clear();
        var updating = new Thread(updater::update);
        try (var other = dataSource.getConnection(); var lock = other.createStatement()) {
            lock.execute("SELECT pg_advisory_lock(hashtext('open_food_facts'))");
            updating.start();
            updating.join(Duration.ofSeconds(1));
            assertThat(DOWNLOADED).isEmpty();
            lock.execute("SELECT pg_advisory_unlock(hashtext('open_food_facts'))");
        }
        updating.join();
        scan(MUESLI).andExpect(jsonPath("$.openFoodFacts").value(nullValue()));
    }

    private long unfinishedTables() {
        return jdbc.queryForObject("SELECT count(*) FROM pg_tables WHERE tablename = 'open_food_facts_product_next'", Long.class);
    }

    private static String ingredient(int grams, String barcode) {
        return "{\"name\":\"Müsli\",\"amount\":" + grams + ",\"unit\":\"g\",\"openFoodFactsBarcode\":"
                + (barcode == null ? "null" : "\"" + barcode + "\"") + "}";
    }

    private ResultActions scan(String barcode) throws Exception {
        return mockMvc.perform(get(BASE + "/foods/scan/" + barcode).with(user(anna)));
    }

    private ResultActions search(String text) throws Exception {
        return mockMvc.perform(get(BASE + "/foods").param("query", text).with(user(anna)));
    }

    private static void offer(String exported, String... products) throws Exception {
        var file = new ByteArrayOutputStream();
        try (var gzip = new GZIPOutputStream(file)) {
            gzip.write(("{\"licence\":\"ODbL\"}\n" + String.join("\n", products) + "\n").getBytes(StandardCharsets.UTF_8));
        }
        OFFERED.put("/data.gz", file.toByteArray());
        OFFERED.put("/products.json", ("{\"licence\":\"ODbL\",\"exported\":\"" + exported + "\",\"products\":" + products.length
                + ",\"downloadPage\":\"https://example.com/data\",\"file\":\"data.gz\",\"bytes\":1,\"sha256\":\""
                + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.toByteArray())) + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
