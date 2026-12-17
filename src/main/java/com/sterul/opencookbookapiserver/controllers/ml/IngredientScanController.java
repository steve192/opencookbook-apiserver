package com.sterul.opencookbookapiserver.controllers.ml;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.controllers.ml.responses.MlJobResponse;
import com.sterul.opencookbookapiserver.controllers.support.MlJobResponses;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@ConditionalOnMlConfigured
@ConditionalOnProperty(prefix = "opencookbook.ml.ingredient-scan", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@RequestMapping("/api/v1/ml/ingredient-scan")
@Tag(name = "Ingredient scanning", description = "Recognising the caller's ingredients in a photograph")
public class IngredientScanController extends BaseController {

    private final MlJobService mlJobService;
    private final MlJobResponses responses;
    private final AuditContext audit;

    public IngredientScanController(MlJobService mlJobService, MlJobResponses responses,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.mlJobService = mlJobService;
        this.responses = responses;
        this.audit = audit;
    }

    @Operation(summary = "Recognise ingredients in a photograph",
            description = "Returns a job to poll. Once it is done, it names those of the caller's own ingredients "
                    + "that are in the picture. Shares the daily allowance of recipe scans; the photograph is never "
                    + "kept for improving recognition.")
    @Audited(AuditAction.INGREDIENT_SCAN_STARTED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MlJobResponse scanIngredients(@RequestParam("image") MultipartFile image) {
        var job = mlJobService.submitIngredientScan(getLoggedInUser(), image);
        audit.target(job.getId());
        return responses.of(job);
    }
}
