package com.sterul.opencookbookapiserver.controllers;

import java.util.Optional;
import java.util.function.Predicate;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.controllers.responses.ApiLevelResponse;
import com.sterul.opencookbookapiserver.controllers.responses.InstanceInfoResponse;
import com.sterul.opencookbookapiserver.controllers.responses.OpenFoodFactsInfo;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.google.GoogleClients;
import com.sterul.opencookbookapiserver.services.instance.Administrators;
import com.sterul.opencookbookapiserver.services.instance.InstanceSettingsService;
import com.sterul.opencookbookapiserver.services.mail.MailAvailability;
import com.sterul.opencookbookapiserver.services.ml.MlAvailabilityService;
import com.sterul.opencookbookapiserver.services.openfoodfacts.OpenFoodFactsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/instance")
@Tag(name = "Instance Info", description = "Info about the server instance")
@Slf4j
public class InstanceInfoController extends BaseController {

    private final OpencookbookConfiguration opencookbookConfiguration;

    /**
     * Absent on an instance with no machine learning subsystem, which is the common case.
     */
    private final Optional<MlAvailabilityService> mlAvailabilityService;

    private final OpenFoodFactsService openFoodFacts;
    private final Administrators administrators;
    private final InstanceSettingsService settings;
    private final MailAvailability mail;

    public InstanceInfoController(OpencookbookConfiguration opencookbookConfiguration,
            Optional<MlAvailabilityService> mlAvailabilityService, OpenFoodFactsService openFoodFacts,
            Administrators administrators,
            InstanceSettingsService settings, MailAvailability mail, SignedInUserService signedInUser) {
        super(signedInUser);
        this.opencookbookConfiguration = opencookbookConfiguration;
        this.mlAvailabilityService = mlAvailabilityService;
        this.openFoodFacts = openFoodFacts;
        this.administrators = administrators;
        this.settings = settings;
        this.mail = mail;
    }

    @Operation(summary = "What this instance offers",
            description = "Read before signing in, so the app only offers what the server can do.")
    @GetMapping("")
    public InstanceInfoResponse getInstanceInfo() {
        return InstanceInfoResponse.builder()
                .sharingEnabled(opencookbookConfiguration.getSharing().isEnabled())
                .householdsEnabled(opencookbookConfiguration.getHouseholds().isEnabled())
                .apiKeysEnabled(opencookbookConfiguration.getApiKeys().isEnabled())
                .ocrImportEnabled(offers(MlAvailabilityService::isRecipeOcrAvailable))
                .ingredientScanEnabled(offers(MlAvailabilityService::isIngredientScanAvailable))
                .nutritionLabelScanEnabled(offers(MlAvailabilityService::isNutritionLabelScanAvailable))
                .packageFrontScanEnabled(offers(MlAvailabilityService::isPackageFrontScanAvailable))
                .openFoodFacts(openFoodFacts.release().map(OpenFoodFactsInfo::of).orElse(null))
                .setupRequired(!administrators.isSetUp())
                .signupMode(settings.getSignupMode())
                .mailEnabled(mail.isEnabled())
                .googleSignIn(GoogleClients.of(opencookbookConfiguration.getAuth().getGoogle()).orElse(null))
                .toolsPublic(opencookbookConfiguration.getTools().isPublic())
                .build();
    }

    @Operation(summary = "Which API levels this instance serves",
            description = "Signed in only, so the server's age stays private. See docs/api-compatibility.md.")
    @GetMapping("/api-level")
    public ApiLevelResponse getApiLevel() {
        return ApiLevelResponse.current();
    }

    private boolean offers(Predicate<MlAvailabilityService> scan) {
        return mlAvailabilityService.filter(scan).isPresent();
    }
}
