package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.tomcat.autoconfigure.TomcatServerProperties;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminInstanceCheckResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminInstanceResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminInstanceResponse.LiveUpdates;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminStorageResponse;
import com.sterul.opencookbookapiserver.controllers.shopping.live.LiveListeners;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.instance.InstanceChecks;
import com.sterul.opencookbookapiserver.services.instance.InstanceOverviewService;
import com.sterul.opencookbookapiserver.services.instance.StorageUsageService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping(AdminPaths.BASE + "/instance")
@Tag(name = "Instance",
        description = "How this instance is configured, whether its services answer and how much it stores")
public class AdminInstanceController extends BaseController {

    private final InstanceOverviewService overviewService;
    private final InstanceChecks checks;
    private final Optional<LiveListeners> liveListeners;
    private final TomcatServerProperties tomcat;
    private final StorageUsageService storageUsage;

    public AdminInstanceController(InstanceOverviewService overviewService, InstanceChecks checks,
            SignedInUserService signedInUser, Optional<LiveListeners> liveListeners, TomcatServerProperties tomcat,
            StorageUsageService storageUsage) {
        super(signedInUser);
        this.overviewService = overviewService;
        this.checks = checks;
        this.liveListeners = liveListeners;
        this.tomcat = tomcat;
        this.storageUsage = storageUsage;
    }

    @Operation(summary = "What the environment configured, and which features that turns on",
            description = "Carries no secret: no SMTP credentials, no machine learning token, nothing about the JWT.")
    @GetMapping
    public AdminInstanceResponse getOverview() {
        return AdminInstanceResponse.of(overviewService.overview(),
                LiveUpdates.of(liveListeners.map(LiveListeners::use), tomcat.getMaxConnections()));
    }

    @Operation(summary = "Ask the mail server, the recipe import and the recipe scan service whether they answer",
            description = "All at once, each for a few seconds at most.")
    @GetMapping("/checks")
    public List<AdminInstanceCheckResponse> runChecks() {
        return checks.runAll().stream().map(AdminInstanceCheckResponse::of).toList();
    }

    @Operation(summary = "Send a test mail to the signed in administrator",
            description = "A failure answers MAIL_DELIVERY_FAILED with the mail server's reason as the message.")
    @Audited(AuditAction.ADMIN_TEST_MAIL_SENT)
    @PostMapping("/test-mail")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sendTestMail() {
        checks.sendTestMail(getLoggedInUser());
    }

    @Operation(summary = "The storage as last measured",
            description = "Measured when the server starts and when an administrator asks for it.")
    @GetMapping("/storage")
    public AdminStorageResponse getStorage() {
        return new AdminStorageResponse(storageUsage.lastMeasurement().orElse(null));
    }

    @Operation(summary = "Measure the storage now",
            description = "Walks every recipe image, so it takes a while on a large instance. "
                    + "The result is read with GET /storage.")
    @Audited(AuditAction.ADMIN_STORAGE_MEASURED)
    @PostMapping("/storage/measure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void measureStorage() {
        storageUsage.measure();
    }
}
