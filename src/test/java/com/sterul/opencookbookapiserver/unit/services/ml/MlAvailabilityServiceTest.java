package com.sterul.opencookbookapiserver.unit.services.ml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.services.ml.MlAvailabilityService;
import com.sterul.opencookbookapiserver.services.ml.MlJobTypes;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemProxy;
import com.sterul.opencookbookapiserver.services.ml.MlUnavailableException;
import com.sterul.opencookbookapiserver.unit.MovableClock;

class MlAvailabilityServiceTest {

    private static final Set<String> EVERYTHING = Set.of(MlJobTypes.RECIPE_OCR, MlJobTypes.INGREDIENT_SCAN,
            MlJobTypes.NUTRITION_LABEL, MlJobTypes.PACKAGE_FRONT);

    private final MlSubsystemProxy proxy = mock(MlSubsystemProxy.class);
    private final OpencookbookConfiguration configuration = new OpencookbookConfiguration();
    private final MovableClock clock = new MovableClock(Instant.parse("2026-12-14T10:00:00Z"));

    private final MlAvailabilityService cut = new MlAvailabilityService(proxy, configuration, clock);

    @BeforeEach
    void setUp() {
        configuration.getMl().setApiToken("token");
        configuration.getMl().getPackageScan().setEnabled(true);
    }

    @Test
    void ingredientScansAreOfferedByASubsystemThatKnowsThem() {
        when(proxy.health()).thenReturn(EVERYTHING);

        assertTrue(cut.isIngredientScanAvailable());
        assertTrue(cut.isRecipeOcrAvailable());
    }

    @Test
    void anOlderSubsystemOffersOnlyRecipeScans() {
        when(proxy.health()).thenReturn(Set.of(MlJobTypes.RECIPE_OCR));

        assertFalse(cut.isIngredientScanAvailable());
        assertFalse(cut.isNutritionLabelScanAvailable());
        assertTrue(cut.isRecipeOcrAvailable());
    }

    @Test
    void ingredientScansCanBeSwitchedOffAlone() {
        when(proxy.health()).thenReturn(EVERYTHING);
        configuration.getMl().getIngredientScan().setEnabled(false);

        assertFalse(cut.isIngredientScanAvailable());
        assertTrue(cut.isNutritionLabelScanAvailable());
        assertTrue(cut.isRecipeOcrAvailable());
    }

    @Test
    void aSubsystemThatOnlyReadsNutritionLabelsOffersNoFronts() {
        when(proxy.health()).thenReturn(Set.of(MlJobTypes.NUTRITION_LABEL));

        assertTrue(cut.isNutritionLabelScanAvailable());
        assertFalse(cut.isPackageFrontScanAvailable());
    }

    @Test
    void readingPackagesCanBeSwitchedOffAlone() {
        when(proxy.health()).thenReturn(EVERYTHING);
        configuration.getMl().getPackageScan().setEnabled(false);

        assertFalse(cut.isNutritionLabelScanAvailable());
        assertFalse(cut.isPackageFrontScanAvailable());
        assertTrue(cut.isIngredientScanAvailable());
    }

    @Test
    void anUnreachableSubsystemOffersNothing() {
        when(proxy.health()).thenThrow(new MlUnavailableException("down"));

        assertFalse(cut.isIngredientScanAvailable());
        assertFalse(cut.isRecipeOcrAvailable());
    }

    @Test
    void aRequestThatGotThroughStillLeavesTheJobTypesToBeAsked() {
        when(proxy.health()).thenReturn(EVERYTHING);
        cut.reportReachable();

        assertTrue(cut.isIngredientScanAvailable());
    }

    @Test
    void theAnswerIsTrustedForAMinute() {
        when(proxy.health()).thenReturn(EVERYTHING);

        cut.isIngredientScanAvailable();
        clock.advanceBy(Duration.ofSeconds(59));
        cut.isIngredientScanAvailable();
        verify(proxy, times(1)).health();

        clock.advanceBy(Duration.ofSeconds(1));
        cut.isIngredientScanAvailable();
        verify(proxy, times(2)).health();
    }
}
