package com.sterul.opencookbookapiserver.controllers.admin;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminBackupRequest;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminBackupSettingsRequest;
import com.sterul.opencookbookapiserver.controllers.admin.requests.AdminUserExportRequest;
import com.sterul.opencookbookapiserver.controllers.admin.responses.AdminBackupSettingsResponse;
import com.sterul.opencookbookapiserver.controllers.backup.BackupRestoreController;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.backup.BackupJobs;
import com.sterul.opencookbookapiserver.services.backup.BackupService;
import com.sterul.opencookbookapiserver.services.backup.BackupSettingsService;
import com.sterul.opencookbookapiserver.services.backup.BackupStore;
import com.sterul.opencookbookapiserver.services.backup.BackupUploads;
import com.sterul.opencookbookapiserver.services.backup.RestoreService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping(AdminPaths.BACKUPS)
@Tag(name = "Backups", description = "Taking, keeping and restoring backups")
public class AdminBackupController extends BackupRestoreController {

    private final BackupStore store;
    private final BackupService backups;
    private final BackupSettingsService settings;
    private final AuditContext audit;

    public AdminBackupController(BackupStore store, BackupJobs jobs, BackupService backups,
            BackupSettingsService settings, BackupUploads uploads, RestoreService restores, AuditContext audit,
            SignedInUserService signedInUser) {
        super(store, jobs, backups, uploads, restores, audit, signedInUser);
        this.store = store;
        this.backups = backups;
        this.settings = settings;
        this.audit = audit;
    }

    @Operation(summary = "Take a backup now", description = "Done in the background; GET tells when it is there.")
    @Audited(AuditAction.ADMIN_BACKUP_TAKEN)
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void takeBackup(@Valid @RequestBody AdminBackupRequest request) {
        audit.put(AuditDetail.BACKUP_CONTENT, request.content());
        backups.backUpNow(request.content(), request.password());
    }

    @Operation(summary = "Export everything stored about one person",
            description = "Done in the background and kept for a day. Cannot be restored.")
    @Audited(AuditAction.ADMIN_USER_DATA_EXPORTED)
    @PostMapping("/user-exports")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void exportUserData(@Valid @RequestBody AdminUserExportRequest request) {
        audit.target(request.userId());
        backups.exportUserData(request.userId(), request.password());
    }

    @Operation(summary = "Download a backup",
            description = "The access token may also be sent as the form field access_token, for a browser's own "
                    + "download.")
    @Audited(AuditAction.ADMIN_BACKUP_DOWNLOADED)
    @PostMapping(AdminPaths.BACKUP_FILE)
    public ResponseEntity<Resource> download(@PathVariable String id) {
        var file = audited(id).file();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.getFileName().toString()).build().toString())
                .body(new FileSystemResource(file));
    }

    @Operation(summary = "Delete a backup")
    @Audited(AuditAction.ADMIN_BACKUP_DELETED)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        store.delete(audited(id));
    }

    @Operation(summary = "When the server takes backups by itself")
    @GetMapping("/settings")
    public AdminBackupSettingsResponse getSettings() {
        return AdminBackupSettingsResponse.of(settings.get());
    }

    @Operation(summary = "Change when the server takes backups by itself")
    @Audited(AuditAction.ADMIN_BACKUP_SETTINGS_CHANGED)
    @PutMapping("/settings")
    public AdminBackupSettingsResponse updateSettings(@Valid @RequestBody AdminBackupSettingsRequest request) {
        return AdminBackupSettingsResponse.of(settings.update(request.toChange()));
    }
}
