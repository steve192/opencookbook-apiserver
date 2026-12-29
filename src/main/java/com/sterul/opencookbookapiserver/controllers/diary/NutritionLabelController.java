package com.sterul.opencookbookapiserver.controllers.diary;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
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
@ConditionalOnProperty(prefix = "opencookbook.ml.nutrition-label", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@RequestMapping("/api/v1/ml/nutrition-label")
@Tag(name = "Food diary")
public class NutritionLabelController extends DiaryControllerBase {

    private final MlJobService mlJobService;
    private final MlJobResponses responses;
    private final AuditContext audit;

    public NutritionLabelController(MlJobService mlJobService, MlJobResponses responses,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.mlJobService = mlJobService;
        this.responses = responses;
        this.audit = audit;
    }

    @Operation(summary = "Read the nutrition table on a photographed package",
            description = "Returns a job to poll. Has a daily allowance of its own; the photograph is never kept for "
                    + "improving recognition.")
    @Audited(AuditAction.NUTRITION_LABEL_SCAN_STARTED)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MlJobResponse scanNutritionLabel(@RequestParam("image") MultipartFile image) {
        var job = mlJobService.submitNutritionLabel(getDiaryKeeper(), image);
        audit.target(job.getId());
        return responses.of(job);
    }
}
