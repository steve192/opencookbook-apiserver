package com.sterul.opencookbookapiserver.controllers.ml;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.controllers.ml.responses.MlJobResponse;
import com.sterul.opencookbookapiserver.controllers.support.MlJobResponses;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Following a scan of any kind once it has been started. */
@RestController
@ConditionalOnMlConfigured
@RequestMapping("/api/v1/ml/jobs")
@Tag(name = "Scans", description = "Checking on and abandoning scans of any kind")
public class MlJobController extends BaseController {

    private final MlJobService mlJobService;
    private final MlJobResponses responses;

    public MlJobController(MlJobService mlJobService, MlJobResponses responses, SignedInUserService signedInUser) {
        super(signedInUser);
        this.mlJobService = mlJobService;
        this.responses = responses;
    }

    @Operation(summary = "Check on a scan")
    @GetMapping("/{id}")
    public MlJobResponse getJob(@PathVariable String id) {
        return responses.of(mlJobService.get(getLoggedInUser(), id));
    }

    @Operation(summary = "Abandon a scan")
    @Audited(AuditAction.SCAN_CANCELLED)
    @DeleteMapping("/{id}")
    public void cancelJob(@PathVariable String id) {
        mlJobService.cancel(getLoggedInUser(), id);
    }
}
