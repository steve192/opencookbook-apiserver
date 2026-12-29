package com.sterul.opencookbookapiserver.unit.configurations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;

/**
 * The machine learning, Google sign-in and data retention names the compose file passes in.
 *
 * These reach the application as environment variables and are bound by spring's own relaxed
 * naming rather than by a placeholder in application.yml, so nothing in this repository
 * mentions them by name. A misspelling would therefore not fail: the setting would silently
 * keep its default, and an operator would be left wondering why the value they set does
 * nothing. This pins the exact spellings in docker-compose.yml.
 */
class ComposeEnvironmentBindingTest {

    @Test
    void everyNameTheComposeFilePassesReachesItsSetting() {
        var ml = bind(Map.of(
                "OPENCOOKBOOK_ML_SERVICEURL", "https://ml.example.com",
                "OPENCOOKBOOK_ML_APITOKEN", "cpml_a_token",
                "OPENCOOKBOOK_ML_REQUESTTIMEOUTSECONDS", "45",
                "OPENCOOKBOOK_ML_JOBTIMEOUTSECONDS", "600",
                "OPENCOOKBOOK_ML_JOBRETENTIONHOURS", "48",
                "OPENCOOKBOOK_ML_JOBSPERUSERPERDAY", "5",
                "OPENCOOKBOOK_ML_RECIPEOCR_ENABLED", "false",
                "OPENCOOKBOOK_ML_RECIPEOCR_MAXPAGES", "3",
                "OPENCOOKBOOK_ML_INGREDIENTSCAN_ENABLED", "false")).getMl();

        assertEquals("https://ml.example.com", ml.getServiceUrl());
        assertEquals("cpml_a_token", ml.getApiToken());
        assertEquals(45, ml.getRequestTimeoutSeconds());
        assertEquals(600, ml.getJobTimeoutSeconds());
        assertEquals(48, ml.getJobRetentionHours());
        assertEquals(false, ml.getRecipeOcr().isEnabled());
        assertEquals(5, ml.getJobsPerUserPerDay());
        assertEquals(3, ml.getRecipeOcr().getMaxPages());
        assertFalse(ml.getIngredientScan().isEnabled());
    }

    @Test
    void readingPackagesHasSettingsOfItsOwn() {
        var packageScan = bind(Map.of(
                "OPENCOOKBOOK_ML_PACKAGESCAN_ENABLED", "true",
                "OPENCOOKBOOK_ML_PACKAGESCAN_JOBSPERUSERPERDAY", "7")).getMl().getPackageScan();

        assertTrue(packageScan.isEnabled());
        assertEquals(7, packageScan.getJobsPerUserPerDay());
    }

    @Test
    void theGoogleClientIdsReachTheirSettings() {
        var google = bind(Map.of(
                "OPENCOOKBOOK_AUTH_GOOGLE_CLIENTID", "web.apps.googleusercontent.com",
                "OPENCOOKBOOK_AUTH_GOOGLE_ANDROIDCLIENTID", "android.apps.googleusercontent.com"))
                .getAuth().getGoogle();

        assertTrue(google.isEnabled());
        assertEquals(List.of("web.apps.googleusercontent.com", "android.apps.googleusercontent.com"),
                google.audiences());
    }

    @Test
    void theRetentionMonthsReachTheirSetting() {
        var retention = bind(Map.of("OPENCOOKBOOK_RETENTION_INACTIVEACCOUNTMONTHS", "6")).getRetention();

        assertEquals(6, retention.getInactiveAccountMonths());
        assertTrue(retention.isEnabled());
    }

    @Test
    void theOpenFoodFactsSettingsReachTheirSettings() {
        var openFoodFacts = bind(Map.of(
                "OPENCOOKBOOK_OPENFOODFACTS_ENABLED", "true",
                "OPENCOOKBOOK_OPENFOODFACTS_SOURCEURL", "https://mirror.example.com/data")).getOpenFoodFacts();

        assertTrue(openFoodFacts.isEnabled());
        assertEquals("https://mirror.example.com/data", openFoodFacts.getSourceUrl());
    }

    @Test
    void theToolSettingReachesItsSetting() {
        assertTrue(bind(Map.of("OPENCOOKBOOK_TOOLS_PUBLIC", "true")).getTools().isPublic());
    }

    @Test
    void anInstallationThatSetsNoneOfThemKeepsTheDefaults() {
        var configuration = bind(Map.of(
                "OPENCOOKBOOK_AUTH_GOOGLE_CLIENTID", "",
                "OPENCOOKBOOK_AUTH_GOOGLE_ANDROIDCLIENTID", ""));
        var ml = configuration.getMl();

        assertTrue(ml.getServiceUrl().isEmpty());
        assertTrue(ml.getRecipeOcr().isEnabled());
        assertEquals(20, ml.getJobsPerUserPerDay());
        assertTrue(ml.getIngredientScan().isEnabled());
        assertFalse(ml.getPackageScan().isEnabled());
        assertEquals(50, ml.getPackageScan().getJobsPerUserPerDay());
        assertEquals(6, ml.getRecipeOcr().getMaxPages());
        assertFalse(configuration.getAuth().getGoogle().isEnabled());
        assertFalse(configuration.getRetention().isEnabled());
        assertFalse(configuration.getTools().isPublic());
        assertFalse(configuration.getOpenFoodFacts().isEnabled());
    }

    private OpencookbookConfiguration bind(Map<String, Object> variables) {
        return Binder.get(environmentWith(variables)).bindOrCreate("opencookbook", OpencookbookConfiguration.class);
    }

    private StandardEnvironment environmentWith(Map<String, Object> variables) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("systemEnvironment", variables));
        return environment;
    }
}
