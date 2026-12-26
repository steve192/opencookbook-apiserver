package com.sterul.opencookbookapiserver.controllers.ml;

import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.controllers.ml.responses.DonatedScansResponse;
import com.sterul.opencookbookapiserver.controllers.ml.responses.MlJobResponse;
import com.sterul.opencookbookapiserver.controllers.ml.responses.PageEdgesResponse;
import com.sterul.opencookbookapiserver.controllers.support.MlJobResponses;
import com.sterul.opencookbookapiserver.services.RecipeService;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.ml.DonatedScansService;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;
import com.sterul.opencookbookapiserver.services.ml.RecipeOcrPayload;
import com.sterul.opencookbookapiserver.services.ml.ScanOutcome;
import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.audit.NotAudited;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

/** Reading a recipe from photographs. */
@RestController
@ConditionalOnMlConfigured
@ConditionalOnProperty(prefix = "opencookbook.ml.recipe-ocr", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@RequestMapping("/api/v1/ml")
@Tag(name = "Recipe scanning", description = "Reading recipes from photographs")
@Slf4j
public class RecipeScanController extends BaseController {

    private final MlJobService mlJobService;
    private final DonatedScansService donatedScans;
    private final RecipeService recipeService;
    private final MlJobResponses responses;
    private final AuditContext audit;

    public RecipeScanController(MlJobService mlJobService,
            DonatedScansService donatedScans,
            RecipeService recipeService,
            MlJobResponses responses,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.mlJobService = mlJobService;
        this.donatedScans = donatedScans;
        this.recipeService = recipeService;
        this.responses = responses;
        this.audit = audit;
    }

    @Operation(summary = "Scan a recipe",
            description = "Upload one or more photographs of one recipe. Returns a job to poll. "
                    + "The payload is optional json: "
                    + "{\"pages\":[{\"crop\":[[x,y],[x,y],[x,y],[x,y]]}],\"language\":\"de\"}, "
                    + "where corners are fractions of the page. With training consent a page may also "
                    + "say where the page was found (detectedCrop) and how often the photograph was "
                    + "turned clockwise (quarterTurns).")
    @Audited(AuditAction.RECIPE_SCAN_STARTED)
    @PostMapping(value = "/recipe-ocr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MlJobResponse scanRecipe(
            @RequestParam("images") List<MultipartFile> images,
            @RequestParam(value = "payload", required = false) String payload,
            @RequestParam(value = "trainingConsent", defaultValue = "false")
            boolean trainingConsent) {

        requirePlausiblePageCount(images);
        var parsed = parse(payload, images.size());

        audit.put(AuditDetail.PAGES, images.size());
        var job = mlJobService.submitRecipeOcr(getLoggedInUser(), images, parsed, trainingConsent);
        audit.target(job.getId());
        return responses.of(job);
    }

    @Operation(summary = "Find the page in a photograph",
            description = "Returns the four corners of the page, as fractions of the picture, "
                    + "for the app to offer as a crop. Answered immediately and costs no "
                    + "allowance. When nothing is found the whole frame comes back with "
                    + "detected=false.")
    @NotAudited
    @PostMapping(value = "/page-edges", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PageEdgesResponse detectPageEdges(
            @RequestParam("image") MultipartFile image) {
        return PageEdgesResponse.from(mlJobService.detectPageEdges(image));
    }

    @Operation(summary = "Correct where the ingredients and the steps are",
            description = "Send the areas somebody marked and the recipe is read again against "
                    + "them. The photograph is not read a second time, so this answers at once. "
                    + "Body: {\"blocks\":{\"ingredients\":[{\"pageIndex\":0,"
                    + "\"box\":[left,top,right,bottom]}],\"steps\":null}}. A kind takes a "
                    + "list of areas, or a single area on its own, or null to say there is "
                    + "none of that in the picture; an absent key means it was not asked "
                    + "about. Corners are fractions of the page.")
    @Audited(AuditAction.RECIPE_SCAN_REFINED)
    @PostMapping("/jobs/{id}/refine")
    public MlJobResponse refineJob(@PathVariable String id,
            @RequestBody(required = false) Map<String, Object> corrections) {

        return responses.of(mlJobService.refine(getLoggedInUser(), id,
                corrections == null ? Map.of() : corrections));
    }

    @Operation(summary = "Say which recipe a scan became",
            description = "Takes the saved recipe and, in the shape of a correction, the areas that were "
                    + "right. Kept to improve recognition, and only for a scan sent with training consent.")
    @Audited(AuditAction.RECIPE_SCAN_OUTCOME_REPORTED)
    @PostMapping("/jobs/{id}/outcome")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportOutcome(@PathVariable String id, @RequestBody @Valid ScanOutcomeRequest request) {
        var owner = getLoggedInUser();
        var recipe = recipeService.getOwnRecipe(request.recipeId(), owner);
        mlJobService.reportOutcome(owner, id, ScanOutcome.of(recipe, request.blocks()));
    }

    @Operation(summary = "Whether you donated scans that could stay without your account",
            description = "False as well when the subsystem is not set up to keep them.")
    @GetMapping("/training-data")
    public DonatedScansResponse getDonatedScans() {
        return new DonatedScansResponse(donatedScans.deletionPageFor(getLoggedInUser()).isPresent());
    }

    @Operation(summary = "Delete what you donated for improving recognition",
            description = "Withdraws consent. The scans themselves stay in your cookbook; the photographs "
                    + "and everything else held by the subsystem are deleted.")
    @Audited(AuditAction.SCAN_TRAINING_DATA_DELETED)
    @DeleteMapping("/training-data")
    public void deleteTrainingData() {
        var deleted = mlJobService.deleteTrainingData(getLoggedInUser());
        log.info("Deleted {} donated image(s) at a user's request", deleted);
    }

    private void requirePlausiblePageCount(List<MultipartFile> images) {
        var maxPages = mlJobService.maxPagesPerRecipe();
        if (images == null || images.isEmpty()) {
            throw new ApiException(ApiErrorCode.VALIDATION_FAILED,
                    "At least one photograph is needed");
        }
        if (images.size() > maxPages) {
            throw new ApiException(ApiErrorCode.SCAN_TOO_MANY_PAGES,
                    "A recipe may span at most " + maxPages + " photographs");
        }
    }

    private RecipeOcrPayload parse(String payload, int imageCount) {
        try {
            return RecipeOcrPayload.parse(payload, imageCount);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ApiErrorCode.MALFORMED_REQUEST, "Unreadable scan payload", e);
        }
    }
}
