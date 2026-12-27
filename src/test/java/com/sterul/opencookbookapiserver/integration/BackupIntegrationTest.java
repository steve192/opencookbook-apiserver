package com.sterul.opencookbookapiserver.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.sterul.opencookbookapiserver.entities.account.ApiScope;
import com.sterul.opencookbookapiserver.entities.backup.BackupContent;
import com.sterul.opencookbookapiserver.repositories.UserDataRepository;
import com.sterul.opencookbookapiserver.repositories.UserRepository;
import com.sterul.opencookbookapiserver.services.AccessTokenService;
import com.sterul.opencookbookapiserver.services.apikeys.ApiKeyService;
import com.sterul.opencookbookapiserver.services.backup.BackupJobs;
import com.sterul.opencookbookapiserver.services.backup.BackupOrigin;
import com.sterul.opencookbookapiserver.services.backup.BackupService;
import com.sterul.opencookbookapiserver.services.backup.BackupStore;
import com.sterul.opencookbookapiserver.services.backup.StoredBackup;
import com.sterul.opencookbookapiserver.services.instance.Maintenance;
import com.sterul.opencookbookapiserver.services.instance.ServerRestart;

import com.jayway.jsonpath.JsonPath;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;

/** Backups of a migrated database, taken and restored with the pg_dump and pg_restore of the database's container. */
@SpringBootTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@ActiveProfiles("integration-test")
class BackupIntegrationTest extends IntegrationTestBase {

    private static final String BACKUPS = "/api/v1/admin/backups";
    private static final String PASSWORD = "a long password";
    private static final Duration PATIENCE = Duration.ofSeconds(30);

    /** Nothing but a secret, an administrator's maintenance of the catalogue, computed anew at any time, or technical. */
    private static final Set<String> NOT_EXPORTED = Set.of("activation_link", "password_reset_link",
            "catalogue_name_rule", "ingredient_relink_run", "ingredient_relink_proposal", "ingredient_relink_member",
            "ingredient_relink_line", "recipe_classification_run", "recipe_classification_proposal",
            "derived_classification", "recipe_nutrition_summary", "shopping_applied_op");

    @TempDir
    static Path folder;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private JdbcConnectionDetails database;
    @Autowired
    private UserRepository users;
    @Autowired
    private BackupStore store;
    @Autowired
    private BackupJobs jobs;
    @Autowired
    private BackupService backups;
    @Autowired
    private AccessTokenService accessTokens;
    @Autowired
    private ApiKeyService apiKeys;
    @Autowired
    private Maintenance maintenance;
    @Autowired
    private ThreadPoolTaskScheduler scheduler;
    @MockitoBean
    private ServerRestart server;

    private Long administrator;

    @DynamicPropertySource
    static void folders(DynamicPropertyRegistry registry) throws IOException {
        var tools = Files.createDirectory(folder.resolve("tools"));
        for (var tool : List.of("pg_dump", "pg_restore")) {
            var script = Files.writeString(tools.resolve(tool), """
                    #!/bin/sh
                    exec docker exec -i -e PGUSER -e PGPASSWORD -e PGDATABASE %s %s "$@"
                    """.formatted(TestDatabase.containerId(), tool));
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwx------"));
        }
        registry.add("opencookbook.backup.postgres-tools-directory", tools::toString);
        registry.add("opencookbook.backup.directory", folder.resolve("backups")::toString);
        registry.add("opencookbook.upload-dir", folder.resolve("images")::toString);
        registry.add("opencookbook.thumbnail-dir", folder.resolve("images/thumbnails")::toString);
    }

    @BeforeEach
    void setUp() {
        administrator = TestInstance.setUp(users).getUserId();
    }

    @AfterEach
    void cleanUp() throws IOException {
        awaitIdle();
        if (maintenance.tryEnter()) {
            maintenance.leave();
        } else {
            maintenance.open();
        }
        store.list().forEach(store::delete);
        jdbc.update("DELETE FROM audit_log");
        jdbc.update("DELETE FROM recipe_image");
        jdbc.update("DELETE FROM refresh_token");
        jdbc.update("DELETE FROM api_key");
        jdbc.update("DELETE FROM recipe");
        jdbc.update("DELETE FROM recipe_collection");
        jdbc.update("DELETE FROM cookpal_user WHERE email_address <> ?", TestInstance.ADMINISTRATOR);
        try (var images = Files.walk(folder.resolve("images"))) {
            images.filter(Files::isRegularFile).forEach(image -> image.toFile().delete());
        }
    }

    @Test
    void theDatabaseAndTheImagesAreRestored() throws Exception {
        var kept = image("kept");
        group("Before the backup");
        signIn();
        var backup = backUp(BackupContent.DATABASE_AND_IMAGES, null);
        assertThat(backup.encrypted()).isFalse();

        jdbc.update("UPDATE recipe_collection SET title = 'After the backup'");
        jdbc.update("DELETE FROM recipe_image");
        Files.delete(imageFile(kept));
        var later = image("later");

        restore(backup, null).andExpect(status().isAccepted());
        verify(server, timeout(PATIENCE.toMillis())).restart();

        assertThat(jdbc.queryForList("SELECT title FROM recipe_collection", String.class))
                .containsExactly("Before the backup");
        assertThat(jdbc.queryForList("SELECT uuid FROM recipe_image", String.class)).containsExactly(kept);
        assertThat(imageFile(kept)).hasContent("kept");
        assertThat(imageFile(later)).doesNotExist();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_token", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'ADMIN_BACKUP_RESTORED' "
                + "AND user_id = ?", Long.class, administrator)).isEqualTo(1);
        // The sequences went back as well: the next id is free.
        group("After the restore");

        mockMvc.perform(get(BACKUPS).with(admin())).andExpect(status().isServiceUnavailable());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void aDatabaseBackupLeavesTheImageFilesAlone() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);
        var later = image("later");

        restore(backup, null).andExpect(status().isAccepted());
        verify(server, timeout(PATIENCE.toMillis())).restart();

        assertThat(imageFile(later)).hasContent("later");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM recipe_image", Long.class)).isZero();
    }

    @Test
    void anEncryptedBackupNeedsItsPassword() throws Exception {
        group("Secret");
        var backup = backUp(BackupContent.DATABASE, PASSWORD);
        assertThat(backup.encrypted()).isTrue();

        restore(backup, null).andExpect(status().isBadRequest());
        restore(backup, "another password").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The password is wrong"));

        jdbc.update("DELETE FROM recipe_collection");
        restore(backup, PASSWORD).andExpect(status().isAccepted());
        verify(server, timeout(PATIENCE.toMillis())).restart();
        assertThat(jdbc.queryForList("SELECT title FROM recipe_collection", String.class)).containsExactly("Secret");
    }

    @Test
    void aFailedRestoreLeavesEverythingAsItWas() throws Exception {
        var restored = image("restored");
        var backup = backUp(BackupContent.DATABASE_AND_IMAGES, null);
        jdbc.update("DELETE FROM recipe_image");
        Files.delete(imageFile(restored));
        group("Must survive");
        // Something the backup knows nothing of depends on a table it wants to replace.
        jdbc.execute("CREATE VIEW in_the_way AS SELECT title FROM recipe_collection");
        try {
            restore(backup, null).andExpect(status().isAccepted());
            awaitIdle();

            assertThat(jdbc.queryForList("SELECT title FROM recipe_collection", String.class))
                    .containsExactly("Must survive");
            assertThat(imageFile(restored)).doesNotExist();
            verify(server, never()).restart();
            mockMvc.perform(get(BACKUPS).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.running").isEmpty())
                    .andExpect(jsonPath("$.lastFailure.kind").value("RESTORE"))
                    .andExpect(jsonPath("$.lastFailure.reason").value(containsString("in_the_way")));
            assertThat(folder.resolve("images/.restore")).doesNotExist();
        } finally {
            jdbc.execute("DROP VIEW in_the_way");
        }
    }

    @Test
    void aDamagedBackupNeverReachesTheDatabase() throws Exception {
        group("Must survive");
        var backup = backUp(BackupContent.DATABASE, PASSWORD);
        var bytes = Files.readAllBytes(backup.file());
        bytes[bytes.length / 2] ^= 1;
        Files.write(backup.file(), bytes);

        restore(backup, PASSWORD);
        awaitIdle();

        assertThat(jobs.lastFailure()).isPresent();
        assertThat(jdbc.queryForList("SELECT title FROM recipe_collection", String.class)).containsExactly("Must survive");
        verify(server, never()).restart();
    }

    @Test
    void aBackupOfAnotherDatabaseVersionIsRefused() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);
        jdbc.update("UPDATE flyway_schema_history SET version = '9999' WHERE installed_rank = "
                + "(SELECT max(installed_rank) FROM flyway_schema_history)");
        try {
            restore(backup, null).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("this server needs 9999")));
        } finally {
            jdbc.update("UPDATE flyway_schema_history SET version = ? WHERE version = '9999'",
                    backup.manifest().schemaVersion());
        }
    }

    @Test
    void aBackupComesBackInPieces() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);
        var bytes = mockMvc.perform(post(fileOf(backup)).with(admin()))
                .andExpect(status().isOk())
                .andExpect(header().longValue("Content-Length", backup.bytes()))
                .andReturn().getResponse().getContentAsByteArray();
        mockMvc.perform(delete(BACKUPS + "/" + backup.id()).with(admin())).andExpect(status().isNoContent());
        assertThat(store.list()).isEmpty();

        var upload = startUpload();
        var half = bytes.length / 2;
        sendPiece(upload, 0, Arrays.copyOfRange(bytes, 0, half)).andExpect(status().isNoContent());
        // Its answer got lost, so it is sent again.
        sendPiece(upload, 0, Arrays.copyOfRange(bytes, 0, half)).andExpect(status().isNoContent());
        sendPiece(upload, half + 1L, Arrays.copyOfRange(bytes, half + 1, bytes.length)).andExpect(status().isConflict());
        sendPiece(upload, half, Arrays.copyOfRange(bytes, half, bytes.length)).andExpect(status().isNoContent());
        mockMvc.perform(post(BACKUPS + "/uploads/" + upload + "/complete").with(admin()))
                .andExpect(status().isNoContent());

        var uploaded = store.list().getFirst();
        assertThat(uploaded.origin()).isEqualTo(BackupOrigin.UPLOADED);
        assertThat(uploaded.file()).hasBinaryContent(bytes);
    }

    @Test
    void aFileThatIsNoBackupIsRefused() throws Exception {
        var upload = startUpload();
        sendPiece(upload, 0, "holiday pictures".getBytes()).andExpect(status().isNoContent());

        mockMvc.perform(post(BACKUPS + "/uploads/" + upload + "/complete").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The file is not a CookPal backup"));
        assertThat(store.list()).isEmpty();
        sendPiece(upload, 0, new byte[] {1}).andExpect(status().isNotFound());
    }

    @Test
    void onlyTheOldestAutomaticBackupsMakeRoom() {
        backUp(BackupContent.DATABASE, null);
        for (var i = 0; i < 3; i++) {
            assertThat(backups.backUpAutomatically(BackupContent.DATABASE, null, 2)).isTrue();
            awaitIdle();
        }

        assertThat(store.list()).extracting(StoredBackup::origin).containsExactly(BackupOrigin.AUTOMATIC,
                BackupOrigin.AUTOMATIC, BackupOrigin.MANUAL);
    }

    @Test
    void anExportHoldsEverythingAboutThePersonAndNothingAboutOthers() throws Exception {
        var person = TestAccounts.ensure(users, "person@example.com").getUserId();
        jdbc.update("INSERT INTO recipe_collection (id, title, owner_user_id) VALUES (nextval('recipe_collection_seq'), 'Mine', ?)",
                person);
        jdbc.update("INSERT INTO recipe (id, title, servings, owner_user_id, note) "
                + "VALUES (nextval('recipe_seq'), 'Soup', 2, ?, 'Less salt')", person);
        jdbc.update("INSERT INTO recipe_collection_recipe SELECT c.id, r.id FROM recipe_collection c, recipe r "
                + "WHERE c.owner_user_id = ? AND r.owner_user_id = c.owner_user_id", person);
        jdbc.update("INSERT INTO favourite_recipe SELECT owner_user_id, id FROM recipe WHERE owner_user_id = ?", person);
        jdbc.update("INSERT INTO cooked_recipe SELECT owner_user_id, id, '2026-12-24' FROM recipe WHERE owner_user_id = ?",
                person);
        group("Somebody else's");
        var foreign = image("somebody else's");
        var photo = image("photo");
        jdbc.update("UPDATE recipe_image SET owner_user_id = ? WHERE uuid = ?", person, photo);
        jdbc.update("INSERT INTO audit_log (id, at, user_id, action, outcome, status, credential, target_type, target_id) "
                + "VALUES (nextval('audit_log_seq'), now(), ?, 'ADMIN_USER_UPDATED', 'SUCCEEDED', 200, 'SESSION', "
                + "'USER', ?)", administrator, String.valueOf(person));

        mockMvc.perform(post(BACKUPS + "/user-exports").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":%d,\"password\":\"%s\"}".formatted(person, PASSWORD)))
                .andExpect(status().isAccepted());
        awaitIdle();
        assertThat(jobs.lastFailure()).isEmpty();

        var export = store.list().getFirst();
        assertThat(export.manifest().userId()).isEqualTo(person);
        try (var zip = new ZipFile(export.file().toFile(), PASSWORD.toCharArray())) {
            assertThat(text(zip, "account.json")).contains("person@example.com").doesNotContain("password_hash");
            assertThat(text(zip, "recipe-collections.json")).contains("Mine", "Soup").doesNotContain("Somebody else's");
            assertThat(text(zip, "favourite-recipes.json")).contains("Soup");
            assertThat(text(zip, "cooked-recipes.json")).contains("Soup", "2026-12-24");
            assertThat(text(zip, "recipes.json")).contains("Soup", "Less salt");
            assertThat(text(zip, "audit-log.json")).contains("ADMIN_USER_UPDATED").doesNotContain("user_id");
            assertThat(text(zip, "shopping-lists.json")).isEqualTo("[\n]\n");
            assertThat(text(zip, "images/" + photo)).isEqualTo("photo");
            assertThat(zip.getFileHeader("images/" + foreign)).isNull();
        }
        restore(export, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("An export of one person's data cannot be restored"));
    }

    @Test
    void everyTableAboutAnAccountIsExportedOrLeftOutOnPurpose() {
        // Also what hangs on such a table and goes with its rows, such as the steps of a recipe.
        var tables = jdbc.queryForList("""
                WITH RECURSIVE about(id) AS (
                    SELECT conrelid FROM pg_constraint WHERE contype = 'f' AND confrelid = 'cookpal_user'::regclass
                    UNION
                    SELECT c.conrelid FROM pg_constraint c JOIN about a ON c.confrelid = a.id WHERE c.contype = 'f')
                SELECT id::regclass::text FROM about""", String.class);
        var queries = String.valueOf(ReflectionTestUtils.getField(UserDataRepository.class, "QUERIES"));

        assertThat(tables).isNotEmpty().filteredOn(table -> NOT_EXPORTED.contains(table)
                == Pattern.compile("(FROM|JOIN) " + table + "\\b").matcher(queries).find()).isEmpty();
    }

    @Test
    void aPersonsExportAndAnAbandonedUploadGoAfterADay() throws Exception {
        var person = TestAccounts.ensure(users, "person@example.com").getUserId();
        backups.exportUserData(person, null);
        awaitIdle();
        startUpload();
        var upload = unfinished();
        backups.deleteExpired();
        assertThat(store.list()).hasSize(1);
        assertThat(upload).exists();

        Files.setLastModifiedTime(upload, FileTime.from(Instant.now().minus(Duration.ofDays(2))));
        backups.deleteExpired();
        assertThat(upload).doesNotExist();
        assertThat(store.list()).hasSize(1);

        describe(store.list().getFirst(), "\"createdAt\":\"[^\"]+\"", "\"createdAt\":\"2026-01-01T00:00:00Z\"");
        backups.deleteExpired();
        assertThat(store.list()).isEmpty();
    }

    @Test
    void aBackupWithoutItsDateIsLeftOut() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);
        backUp(BackupContent.DATABASE, null);
        describe(backup, "\"createdAt\":\"[^\"]+\",", "");

        assertThat(store.list()).hasSize(1);
    }

    @Test
    void anOpenTransactionDoesNotHoldUpTheRestore() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);
        try (var forgotten = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                database.getPassword())) {
            forgotten.setAutoCommit(false);
            forgotten.createStatement().execute("SELECT count(*) FROM recipe_collection");

            restore(backup, null).andExpect(status().isAccepted());
            verify(server, timeout(PATIENCE.toMillis())).restart();
        }
    }

    @Test
    void theServerRestartsAlthoughTheImagesCouldNotBeCleanedUp() throws Exception {
        var backup = backUp(BackupContent.DATABASE_AND_IMAGES, null);
        var thumbnails = folder.resolve("images/thumbnails");
        Files.delete(thumbnails);
        try {
            restore(backup, null).andExpect(status().isAccepted());
            verify(server, timeout(PATIENCE.toMillis())).restart();
        } finally {
            Files.createDirectory(thumbnails);
        }
    }

    @Test
    void scheduledJobsWaitForTheEndOfMaintenance() throws Exception {
        var runs = new AtomicInteger();
        assertThat(maintenance.close(PATIENCE)).isTrue();
        var job = scheduler.scheduleWithFixedDelay(runs::incrementAndGet, Duration.ofMillis(10));
        try {
            Thread.sleep(200);
            assertThat(runs).hasValue(0);

            maintenance.open();
            await().atMost(PATIENCE).until(() -> runs.get() > 1);
        } finally {
            job.cancel(false);
        }
    }

    @Test
    void theSettingsNeverShowThePassword() throws Exception {
        var settings = """
                {"rhythm":"%s","dayOfWeek":"FRIDAY","timeOfDay":"04:30","timeZone":"Europe/Berlin",
                "content":"%s","encrypted":%s,"password":%s,"keptBackups":3}""";
        update(settings.formatted("OFF", "DATABASE", true, "null")).andExpect(status().isBadRequest());
        update(settings.formatted("OFF", "USER_DATA", false, "null")).andExpect(status().isBadRequest());
        var answer = update(settings.formatted("OFF", "DATABASE", true, "\"" + PASSWORD + "\""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.encrypted").value(true))
                .andExpect(jsonPath("$.keptBackups").value(3))
                .andReturn().getResponse().getContentAsString();
        assertThat(answer).doesNotContain(PASSWORD);

        update(settings.formatted("OFF", "DATABASE", true, "null")).andExpect(status().isOk());
        assertThat(storedPassword()).isEqualTo(PASSWORD);
        update(settings.formatted("OFF", "DATABASE", false, "null")).andExpect(status().isOk());
        assertThat(storedPassword()).isNull();
    }

    @Test
    void anOrdinaryAccountGetsNothing() throws Exception {
        var person = user("person@example.com");
        mockMvc.perform(get(BACKUPS).with(person)).andExpect(status().isForbidden());
        mockMvc.perform(post(BACKUPS + "/any/file").with(person)).andExpect(status().isForbidden());
        mockMvc.perform(get(BACKUPS)).andExpect(status().isUnauthorized());
    }

    @Test
    void aBrowserDownloadsWithTheTokenInItsForm() throws Exception {
        var backup = backUp(BackupContent.DATABASE, null);

        mockMvc.perform(form(fileOf(backup), accessToken(TestInstance.ADMINISTRATOR, Instant.now())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString(backup.id() + ".zip")))
                .andExpect(content().bytes(Files.readAllBytes(backup.file())));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'ADMIN_BACKUP_DOWNLOADED' "
                + "AND user_id = ?", Long.class, administrator)).isEqualTo(1);
    }

    @Test
    void aFormGetsNoFurtherThanItsToken() throws Exception {
        TestAccounts.ensure(users, "person@example.com");
        var apiKey = apiKeys.create(users.findByEmailAddress(TestInstance.ADMINISTRATOR), "Any",
                Set.of(ApiScope.SHOPPING_READ)).secret();
        var file = BACKUPS + "/any/file";
        var token = accessToken(TestInstance.ADMINISTRATOR, Instant.now());

        mockMvc.perform(form(file, accessToken("person@example.com", Instant.now())))
                .andExpect(status().isForbidden());
        mockMvc.perform(form(file, accessToken(TestInstance.ADMINISTRATOR, Instant.now().minus(Duration.ofHours(3)))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REAUTHENTICATION_REQUIRED"));
        mockMvc.perform(form(file, apiKey)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(file).contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(status().isUnauthorized());
        // In the URL it would end up in logs, and no other endpoint takes a form.
        mockMvc.perform(post(file).queryParam("access_token", token)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)).andExpect(status().isUnauthorized());
        mockMvc.perform(form(BACKUPS + "/uploads", token)).andExpect(status().isUnauthorized());
    }

    private static MockHttpServletRequestBuilder form(String path, String token) {
        // formField alone adds a charset, which browsers do not send and the token resolver refuses.
        return post(path).contentType(MediaType.APPLICATION_FORM_URLENCODED).formField("access_token", token);
    }

    private static String fileOf(StoredBackup backup) {
        return BACKUPS + "/" + backup.id() + "/file";
    }

    private String accessToken(String emailAddress, Instant passwordAt) {
        return accessTokens.issue(users.findByEmailAddress(emailAddress), "session", passwordAt);
    }

    private StoredBackup backUp(BackupContent content, String password) {
        backups.backUpNow(content, password);
        awaitIdle();
        assertThat(jobs.lastFailure()).isEmpty();
        return store.list().getFirst();
    }

    private void awaitIdle() {
        await().atMost(PATIENCE).until(() -> jobs.running().isEmpty());
    }

    private ResultActions restore(StoredBackup backup, String password)
            throws Exception {
        return mockMvc.perform(post(BACKUPS + "/" + backup.id() + "/restore").with(admin())
                .contentType(MediaType.APPLICATION_JSON)
                .content(password == null ? "{}" : "{\"password\":\"" + password + "\"}"));
    }

    private ResultActions update(String settings) throws Exception {
        return mockMvc.perform(put(BACKUPS + "/settings").with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content(settings));
    }

    private String startUpload() throws Exception {
        var answer = mockMvc.perform(post(BACKUPS + "/uploads").with(admin())).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(answer, "$.id");
    }

    private ResultActions sendPiece(String upload, long offset, byte[] piece)
            throws Exception {
        return mockMvc.perform(put(BACKUPS + "/uploads/" + upload).param("offset", String.valueOf(offset))
                .with(admin()).contentType(MediaType.APPLICATION_OCTET_STREAM).content(piece));
    }

    private Path unfinished() throws IOException {
        try (var files = Files.list(folder.resolve("backups"))) {
            return files.filter(file -> file.toString().endsWith(".part")).findFirst().orElseThrow();
        }
    }

    private String storedPassword() {
        return jdbc.queryForObject("SELECT password FROM backup_settings", String.class);
    }

    /** Changes what a backup says about itself. */
    private static void describe(StoredBackup backup, String pattern, String replacement) throws IOException {
        try (var zip = new ZipFile(backup.file().toFile())) {
            var description = text(zip, "backup.json").replaceFirst(pattern, replacement);
            var entry = new ZipParameters();
            entry.setFileNameInZip("backup.json");
            zip.addStream(new ByteArrayInputStream(description.getBytes()), entry);
        }
    }

    private void group(String title) {
        jdbc.update("INSERT INTO recipe_collection (id, title, owner_user_id) VALUES (nextval('recipe_collection_seq'), ?, ?)",
                title, administrator);
    }

    private String image(String content) throws IOException {
        var uuid = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO recipe_image (uuid, owner_user_id) VALUES (?, ?)", uuid, administrator);
        Files.writeString(imageFile(uuid), content);
        return uuid;
    }

    private Path imageFile(String uuid) {
        return folder.resolve("images").resolve(uuid);
    }

    private void signIn() {
        jdbc.update("INSERT INTO refresh_token (id, owner_user_id, valid_until, token_hash, session_id) "
                + "VALUES (nextval('refresh_token_seq'), ?, now(), 'hash', 'session')", administrator);
    }

    private static String text(ZipFile zip, String entry) throws IOException {
        try (var content = zip.getInputStream(zip.getFileHeader(entry))) {
            return new String(content.readAllBytes());
        }
    }

    private RequestPostProcessor admin() {
        return TestAccounts.operator(TestInstance.ADMINISTRATOR);
    }
}
