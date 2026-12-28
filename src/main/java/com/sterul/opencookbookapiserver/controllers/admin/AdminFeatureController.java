package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminFeatureAudienceRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminFeatureResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.features.FeatureService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(AdminPaths.BASE + "/features")
@Tag(name = "Features", description = "Who can already use a feature that is still being tried out")
public class AdminFeatureController {

    private final FeatureService features;
    private final AuditContext audit;

    public AdminFeatureController(FeatureService features, AuditContext audit) {
        this.features = features;
        this.audit = audit;
    }

    @Operation(summary = "Every feature being tried out, and who has it")
    @GetMapping
    public List<AdminFeatureResponse> getAll() {
        return Stream.of(Feature.values()).map(this::response).toList();
    }

    @Operation(summary = "Choose who has a feature")
    @Audited(AuditAction.FEATURE_AUDIENCE_CHANGED)
    @PutMapping("/{feature}")
    public AdminFeatureResponse setAudience(@PathVariable Feature feature,
            @Valid @RequestBody AdminFeatureAudienceRequest request) {
        audit.put(AuditDetail.FEATURE, feature);
        audit.put(AuditDetail.AUDIENCE, request.audience());
        features.setAudience(feature, request.audience());
        return response(feature);
    }

    @Operation(summary = "Give somebody a feature")
    @Audited(AuditAction.FEATURE_TESTER_ADDED)
    @PutMapping("/{feature}/testers/{userId}")
    public AdminFeatureResponse addTester(@PathVariable Feature feature, @PathVariable Long userId) {
        audit.put(AuditDetail.FEATURE, feature);
        features.addTester(feature, userId);
        return response(feature);
    }

    @Operation(summary = "Take a feature from somebody", description = "What they stored with it stays.")
    @Audited(AuditAction.FEATURE_TESTER_REMOVED)
    @DeleteMapping("/{feature}/testers/{userId}")
    public AdminFeatureResponse removeTester(@PathVariable Feature feature, @PathVariable Long userId) {
        audit.put(AuditDetail.FEATURE, feature);
        features.removeTester(feature, userId);
        return response(feature);
    }

    private AdminFeatureResponse response(Feature feature) {
        var testers = features.testersOf(feature).stream()
                .map(tester -> new AdminFeatureResponse.Tester(tester.account().getUserId(),
                        tester.account().getEmailAddress(), tester.account().getLastActiveAt(), tester.since()))
                .toList();
        return new AdminFeatureResponse(feature, features.audienceOf(feature), testers, features.countTurnedOn(feature));
    }
}
