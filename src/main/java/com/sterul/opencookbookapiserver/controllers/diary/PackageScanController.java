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
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.diary.Barcode;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@ConditionalOnMlConfigured
@ConditionalOnProperty(prefix = "opencookbook.ml.package-scan", name = "enabled", havingValue = "true")
@RequestMapping("/api/v1/ml")
@Tag(name = "Food diary")
public class PackageScanController extends DiaryControllerBase {

    private static final String SCAN_DESCRIPTION = "Returns a job to poll. Both scans of a package share a daily "
            + "allowance of their own; the photograph is never kept for improving recognition.";

    private final MlJobService mlJobService;
    private final MlJobResponses responses;
    private final AuditContext audit;

    public PackageScanController(MlJobService mlJobService, MlJobResponses responses,
            SignedInUserService signedInUser, AuditContext audit) {
        super(signedInUser);
        this.mlJobService = mlJobService;
        this.responses = responses;
        this.audit = audit;
    }

    @Operation(summary = "Read the nutrition table on a photographed package",
            description = SCAN_DESCRIPTION)
    @Audited(AuditAction.NUTRITION_LABEL_SCAN_STARTED)
    @PostMapping(path = "/nutrition-label", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MlJobResponse scanNutritionLabel(@RequestParam("image") MultipartFile image) {
        return started(mlJobService.submitNutritionLabel(getDiaryKeeper(), image));
    }

    @Operation(summary = "Read brand and name off the front of a photographed package",
            description = SCAN_DESCRIPTION + " With the barcode the brand is recognised more often.")
    @Audited(AuditAction.PACKAGE_FRONT_SCAN_STARTED)
    @PostMapping(path = "/package-front", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MlJobResponse scanPackageFront(@RequestParam("image") MultipartFile image,
            @RequestParam(required = false) String barcode) {
        var gtin = barcode == null ? null : Barcode.gtin(barcode);
        return started(mlJobService.submitPackageFront(getDiaryKeeper(), image, gtin));
    }

    private MlJobResponse started(MlJob job) {
        audit.target(job.getId());
        return responses.of(job);
    }
}
