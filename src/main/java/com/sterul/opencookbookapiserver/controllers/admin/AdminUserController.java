package com.sterul.opencookbookapiserver.controllers.admin;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminUserRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminPasswordResetResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminUserOverviewResponse;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminUserResponse;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping(AdminPaths.BASE + "/users")
@Tag(name = "Users", description = "Users admin api")
@Slf4j
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "Every account on this instance, with how much each one holds")
    @GetMapping
    public List<AdminUserOverviewResponse> getAll() {
        log.info("Admin: Accessing all users");
        return userService.getAllUserHoldings().stream()
                .map(AdminUserOverviewResponse::fromHoldings)
                .toList();
    }

    @Operation(summary = "One account")
    @GetMapping("/{id}")
    public AdminUserResponse getOne(@PathVariable Long id) {
        return AdminUserResponse.fromEntity(userService.getUserById(id));
    }

    @Operation(summary = "Change an account's address, activation and role",
            description = "Everything given replaces what was there, so leaving the role out "
                    + "takes it away. The last administrator who can sign in cannot be changed "
                    + "into somebody who cannot.")
    @Audited(AuditAction.ADMIN_USER_UPDATED)
    @PutMapping("/{id}")
    public AdminUserResponse updateUser(@PathVariable Long id, @Valid @RequestBody AdminUserRequest request) {
        log.info("Admin: Updating user {}", id);
        return AdminUserResponse.fromEntity(userService.updateUser(id, request.getEmailAddress(),
                request.getActivated(), request.getRole()));
    }

    @Operation(summary = "Delete an account and everything it holds")
    @Audited(AuditAction.ADMIN_USER_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@PathVariable Long id) {
        log.info("Admin: Deleting user {}", id);
        userService.deleteUser(userService.getUserById(id), false);
    }

    @Operation(summary = "Let somebody sign in again")
    @Audited(AuditAction.ADMIN_USER_ACTIVATED)
    @PostMapping("/{id}/activate")
    public AdminUserResponse activateUser(@PathVariable Long id) {
        log.info("Admin: Activating user {}", id);
        return AdminUserResponse.fromEntity(userService.setUserActivation(id, true));
    }

    @Operation(summary = "Lock an account", description = "The account and its data stay; nobody can sign in to it.")
    @Audited(AuditAction.ADMIN_USER_DEACTIVATED)
    @PostMapping("/{id}/deactivate")
    public AdminUserResponse deactivateUser(@PathVariable Long id) {
        log.info("Admin: Deactivating user {}", id);
        return AdminUserResponse.fromEntity(userService.setUserActivation(id, false));
    }

    @Operation(summary = "Create a password reset link to hand over",
            description = "The same link, valid for an hour, as one asked for at the login screen. Mailed "
                    + "as well when this instance can send mail.")
    @Audited(AuditAction.ADMIN_PASSWORD_RESET_CREATED)
    @PostMapping("/{id}/password-reset")
    public AdminPasswordResetResponse createPasswordReset(@PathVariable Long id) {
        var reset = userService.createPasswordResetForAdministrator(id);
        return new AdminPasswordResetResponse(reset.link(), reset.mailed());
    }
}
