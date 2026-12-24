package com.sterul.opencookbookapiserver.controllers;

import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.google.ConditionalOnGoogleSignIn;
import com.sterul.opencookbookapiserver.controllers.requests.GoogleSignInRequest;
import com.sterul.opencookbookapiserver.controllers.responses.UserLoginResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimitTier;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimited;
import com.sterul.opencookbookapiserver.services.UserService;
import com.sterul.opencookbookapiserver.services.google.GoogleSignInService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@ConditionalOnGoogleSignIn
@RequestMapping("/api/v1/users/login/google")
@Tag(name = "Users")
public class GoogleSignInController {

    private final GoogleSignInService googleSignIns;
    private final UserService users;

    public GoogleSignInController(GoogleSignInService googleSignIns, UserService users) {
        this.googleSignIns = googleSignIns;
        this.users = users;
    }

    @Operation(summary = "Signs in with a Google ID token",
            description = "Opens the account of the address Google verified, if Google hosts that address (Gmail, "
                    + "Workspace). Without an account, one is created when the instance is open or the invitation is "
                    + "valid. The admin api still asks for the password.")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.SIGNED_IN_WITH_GOOGLE)
    @PostMapping
    public UserLoginResponse signIn(@Valid @RequestBody GoogleSignInRequest request, Version client) {
        var tokens = googleSignIns.signIn(request.idToken(), request.invitation());
        users.rememberLanguageOfSignIn(tokens.user(), ApiLevel.atMost(client, ApiLevel.L2));
        return UserLoginResponse.of(tokens);
    }
}
