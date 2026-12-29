package com.sterul.opencookbookapiserver.controllers;

import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.accept.SemanticApiVersionParser.Version;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.audit.NotAudited;
import com.sterul.opencookbookapiserver.configurations.features.RequiresFeature;
import com.sterul.opencookbookapiserver.configurations.security.CurrentSignIn;
import com.sterul.opencookbookapiserver.configurations.security.NotForDemoAccounts;
import com.sterul.opencookbookapiserver.controllers.exceptions.UnauthorizedException;
import com.sterul.opencookbookapiserver.controllers.requests.DisplayNameRequest;
import com.sterul.opencookbookapiserver.controllers.requests.FoodDiaryRequest;
import com.sterul.opencookbookapiserver.controllers.requests.HiddenDiaryMealsRequest;
import com.sterul.opencookbookapiserver.controllers.requests.LanguageRequest;
import com.sterul.opencookbookapiserver.controllers.requests.LogoutRequest;
import com.sterul.opencookbookapiserver.controllers.requests.PasswordChangeRequest;
import com.sterul.opencookbookapiserver.controllers.requests.PasswordResetExecutionRequest;
import com.sterul.opencookbookapiserver.controllers.requests.PasswordResetRequest;
import com.sterul.opencookbookapiserver.controllers.requests.RefreshTokenRequest;
import com.sterul.opencookbookapiserver.controllers.requests.ResendActivationLinkRequest;
import com.sterul.opencookbookapiserver.controllers.requests.ShoppingSettingsRequest;
import com.sterul.opencookbookapiserver.controllers.requests.StartPageRequest;
import com.sterul.opencookbookapiserver.controllers.requests.UserCreationRequest;
import com.sterul.opencookbookapiserver.controllers.requests.UserLoginRequest;
import com.sterul.opencookbookapiserver.controllers.responses.RefreshTokenResponse;
import com.sterul.opencookbookapiserver.controllers.responses.SignupResponse;
import com.sterul.opencookbookapiserver.controllers.responses.UserInfoResponse;
import com.sterul.opencookbookapiserver.controllers.responses.UserLoginResponse;
import com.sterul.opencookbookapiserver.entities.account.Role;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.entities.features.Feature;
import com.sterul.opencookbookapiserver.errors.ApiException;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimitTier;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimited;
import com.sterul.opencookbookapiserver.services.SignInService;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.SignupService;
import com.sterul.opencookbookapiserver.services.UserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.features.FeatureService;
import com.sterul.opencookbookapiserver.services.instance.ApiLevel;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.mail.MessagingException;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Authentication and management of own user")
public class UserController extends BaseController {

    private final AuthenticationManager authenticationManager;
    private final SignInService signIns;
    private final UserService userService;
    private final SignupService signupService;
    private final FeatureService features;
    private final AuditContext audit;

    public UserController(AuthenticationManager authenticationManager, SignInService signIns,
            UserService userService, SignupService signupService,
            FeatureService features, AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.authenticationManager = authenticationManager;
        this.signIns = signIns;
        this.userService = userService;
        this.signupService = signupService;
        this.features = features;
        this.audit = audit;
    }

    @Operation(summary = "Creates a new user",
            description = "With an invitation the account is active at once. Without one it waits for "
                    + "the mailed confirmation link, or for an administrator on an instance without mail.")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.SIGNED_UP)
    @PostMapping("/signup")
    public SignupResponse signup(@Valid @RequestBody UserCreationRequest request) {
        return new SignupResponse(signupService.signup(request.emailAddress(), request.password(),
                request.invitation()));
    }

    @Operation(summary = "Logs a user in", description = "Logs in and generates tokens for authentication")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.SIGNED_IN)
    @PostMapping("/login")
    public ResponseEntity<UserLoginResponse> login(@Valid @RequestBody UserLoginRequest authenticationRequest,
            Version client) {
        authenticate(authenticationRequest.emailAddress(), authenticationRequest.password());

        var user = userService.getUserByEmail(authenticationRequest.emailAddress());
        userService.rememberLanguageOfSignIn(user, ApiLevel.atMost(client, ApiLevel.L2));

        return ResponseEntity.ok(UserLoginResponse.of(signIns.signInWithPassword(user)));
    }

    @Operation(summary = "Request a password reset for the given user",
            description = "Answers 200 whether or not the address belongs to an account, so that "
                    + "this cannot be used to find out which addresses are registered. The "
                    + "exceptions are an instance without mail and a mail server that will not "
                    + "accept the message, which are reported rather than silently swallowed.")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.PASSWORD_RESET_REQUESTED)
    @PostMapping("/requestPasswordReset")
    public ResponseEntity<Void> requestPasswordReset(
            @Valid @RequestBody PasswordResetRequest passwordResetRequest)
            throws MessagingException {
        userService.requestPasswordReset(passwordResetRequest.getEmailAddress());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Executes a password reset")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.PASSWORD_RESET)
    @PostMapping("/resetPassword")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody PasswordResetExecutionRequest request) {
        userService.resetPassword(request.getNewPassword(), request.getPasswordResetId());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Sets a new password", description = "Every other sign in of the account ends.")
    @NotForDemoAccounts
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.PASSWORD_CHANGED)
    @PostMapping("/changePassword")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request,
            @CurrentSignIn String sessionId) {
        var loggedInUser = this.getLoggedInUser();
        if (!userService.isPasswordCorrect(loggedInUser.getEmailAddress(), request.getOldPassword())) {
            throw new UnauthorizedException();
        }

        userService.changePassword(loggedInUser, request.getNewPassword(), sessionId);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Activates a user, using an activation id")
    @RateLimited(RateLimitTier.GUESSABLE)
    @GetMapping("/activate")
    public ResponseEntity<UserLoginResponse> activateUser(@Valid @RequestParam String activationId) {
        var user = userService.activateUser(activationId);
        return ResponseEntity.ok(UserLoginResponse.of(signIns.signInWithoutPassword(user)));
    }

    @Operation(summary = "Resends an activation link to the users email address. Ignores requests for accounts that do not wait for the confirmation, addresses without an account and instances without mail")
    @RateLimited(RateLimitTier.GUESSABLE)
    @Audited(AuditAction.ACTIVATION_LINK_RESENT)
    @PostMapping("/resendActivationLink")
    public ResponseEntity<Void> resendActivationLink(
            @Valid @RequestBody ResendActivationLinkRequest request) throws MessagingException {
        userService.resendActivationLink(request.getEmailAddress());
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Get information about authenticated user account")
    @GetMapping("/self")
    public UserInfoResponse getOwnUserInfo() {
        var user = getLoggedInUser();
        var response = new UserInfoResponse();
        response.setEmail(user.getEmailAddress());
        response.setDisplayName(user.getDisplayName());
        response.setOnboarded(user.isOnboarded());
        response.setShoppingProvider(user.getShoppingProvider());
        response.setShoppingSuggestions(user.isShoppingSuggestions());
        response.setLanguage(user.getLanguage());
        response.setFeatures(features.of(user));
        response.setFoodDiary(user.getFoodDiary());
        response.setStartPage(user.getStartPage());
        response.setHiddenDiaryMeals(user.getHiddenDiaryMeals());
        // The account's role, not the request's authorities, which also say how it signed in.
        response.setRoles(Stream.ofNullable(user.getRoles()).map(Role::name).toList());
        return response;
    }

    @Operation(summary = "Set the name fellow household members see",
            description = "A blank name clears it; the account then falls back to a masked address.")
    @Audited(AuditAction.DISPLAY_NAME_CHANGED)
    @PutMapping("/self/displayName")
    public UserInfoResponse setDisplayName(@Valid @RequestBody DisplayNameRequest request) {
        userService.setDisplayName(getLoggedInUser(), request.displayName());
        return getOwnUserInfo();
    }

    @Operation(summary = "Set the account's language",
            description = "Mails, food names and readings follow it on every device. One of the instance's "
                    + "languages. Once it is set, only signing in from an app up to API level 2 still changes it.")
    @Audited(AuditAction.LANGUAGE_CHANGED)
    @PutMapping("/self/language")
    public UserInfoResponse setLanguage(@Valid @RequestBody LanguageRequest request) {
        userService.setLanguage(getLoggedInUser(), request.language());
        return getOwnUserInfo();
    }

    @Operation(summary = "Change shopping settings",
            description = "Where shopping imports go (the app asks on the first import and shows only the chosen "
                    + "provider afterwards) and whether the app suggests regularly bought items. A missing field "
                    + "stays as it is.")
    @Audited(AuditAction.SHOPPING_SETTINGS_CHANGED)
    @PutMapping("/self/shoppingSettings")
    public UserInfoResponse setShoppingSettings(@Valid @RequestBody ShoppingSettingsRequest request) {
        userService.setShoppingSettings(getLoggedInUser(), request.provider(), request.suggestions());
        return getOwnUserInfo();
    }

    @Operation(summary = "Keep a food diary, or stop",
            description = "Starting is the consent to storing what they eat. Stopping keeps the entries.")
    @RequiresFeature(Feature.FOOD_DIARY)
    @Audited(AuditAction.FOOD_DIARY_SET)
    @PutMapping("/self/food-diary")
    public UserInfoResponse setFoodDiary(@Valid @RequestBody FoodDiaryRequest request) {
        audit.put(AuditDetail.ENABLED, request.enabled());
        userService.setFoodDiary(getLoggedInUser(), request.enabled());
        return getOwnUserInfo();
    }

    @Operation(summary = "Choose where the app opens")
    @RequiresFeature(Feature.FOOD_DIARY)
    @Audited(AuditAction.START_PAGE_CHANGED)
    @PutMapping("/self/start-page")
    public UserInfoResponse setStartPage(@Valid @RequestBody StartPageRequest request) {
        userService.setStartPage(getLoggedInUser(), request.startPage());
        return getOwnUserInfo();
    }

    @Operation(summary = "Choose the meals the diary leaves out", description = "What was entered for them stays.")
    @RequiresFeature(Feature.FOOD_DIARY)
    @Audited(AuditAction.HIDDEN_DIARY_MEALS_CHANGED)
    @PutMapping("/self/hidden-diary-meals")
    public UserInfoResponse setHiddenDiaryMeals(@Valid @RequestBody HiddenDiaryMealsRequest request) {
        userService.setHiddenDiaryMeals(getLoggedInUser(), request.meals());
        return getOwnUserInfo();
    }

    @Operation(summary = "Finish the first-run setup",
            description = "Takes the display name the setup screen asked for and marks the account "
                    + "as set up, so it is only ever asked once.")
    @Audited(AuditAction.ONBOARDING_COMPLETED)
    @PostMapping("/self/onboarding")
    public UserInfoResponse completeOnboarding(@Valid @RequestBody DisplayNameRequest request) {
        userService.completeOnboarding(getLoggedInUser(), request.displayName());
        return getOwnUserInfo();
    }

    @Operation(summary = "Delete authenticated user account",
            description = "The last administrator who can sign in cannot delete themselves; the "
                    + "instance would be left with nobody able to administer it. Scans donated to "
                    + "improve recognition are deleted as well, unless they are to be kept.")
    @NotForDemoAccounts
    @Audited(AuditAction.ACCOUNT_DELETED)
    @DeleteMapping("/self")
    public ResponseEntity<Void> deleteOwnUser(@RequestParam(defaultValue = "false") boolean keepDonatedScans) {
        userService.deleteUser(getLoggedInUser(), keepDonatedScans);
        return ResponseEntity.ok().build();
    }

    @Operation(summary = "Generate a JWT token from a refresh token",
            description = "The JWT token is used to authenticate against all apis using the \"Authorization: Bearer "
                    + "<token>\" header field. The answer also carries the refresh token to use from now on; "
                    + "presenting a replaced one again ends the sign in.")
    @NotAudited
    @PostMapping("/refreshToken")
    public RefreshTokenResponse renewToken(@Valid @RequestBody RefreshTokenRequest refreshTokenRequest,
            Version client) {
        var tokens = signIns.rotate(refreshTokenRequest.getRefreshToken());
        userService.rememberLanguageOfSignIn(tokens.user(), ApiLevel.atMost(client, ApiLevel.L2));

        var response = new RefreshTokenResponse();
        response.setToken(tokens.accessToken());
        response.setRefreshToken(tokens.refreshToken());
        return response;
    }

    @Operation(summary = "Sign out", description = "Ends the sign in the refresh token belongs to, on this device. "
            + "Answers the same for a token that is unknown or already spent.")
    @Audited(AuditAction.SIGNED_OUT)
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody LogoutRequest request) {
        signIns.end(request.refreshToken());
    }

    private void authenticate(String username, String password) {
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, password));
        } catch (BadCredentialsException e) {
            throw new UnauthorizedException();
        } catch (DisabledException e) {
            throw new ApiException(userService.explainLockedAccount(username));
        }
    }
}
