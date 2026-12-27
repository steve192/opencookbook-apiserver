package com.sterul.opencookbookapiserver.controllers.backup;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.configurations.audit.Audited;
import com.sterul.opencookbookapiserver.configurations.audit.NotAudited;
import com.sterul.opencookbookapiserver.controllers.BaseController;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.audit.AuditAction;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimitTier;
import com.sterul.opencookbookapiserver.ratelimiting.RateLimited;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.audit.AuditDetail;
import com.sterul.opencookbookapiserver.services.backup.BackupJobs;
import com.sterul.opencookbookapiserver.services.backup.BackupService;
import com.sterul.opencookbookapiserver.services.backup.BackupStore;
import com.sterul.opencookbookapiserver.services.backup.BackupUploads;
import com.sterul.opencookbookapiserver.services.backup.RestoreService;
import com.sterul.opencookbookapiserver.services.backup.StoredBackup;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;

/** Listing, sending in and restoring backups: for administrators, and for whoever sets up a new instance. */
@RestController
public abstract class BackupRestoreController extends BaseController {

    private final BackupStore store;
    private final BackupJobs jobs;
    private final BackupService backups;
    private final BackupUploads uploads;
    private final RestoreService restores;
    private final AuditContext audit;

    protected BackupRestoreController(BackupStore store, BackupJobs jobs, BackupService backups, BackupUploads uploads,
            RestoreService restores, AuditContext audit, SignedInUserService signedInUser) {
        super(signedInUser);
        this.store = store;
        this.jobs = jobs;
        this.backups = backups;
        this.uploads = uploads;
        this.restores = restores;
        this.audit = audit;
    }

    @Operation(summary = "The stored backups, newest first, and what is being done")
    @GetMapping
    public BackupsResponse getBackups() {
        return BackupsResponse.of(offered(), jobs, backups.schemaVersion(), store.isLostWithContainer());
    }

    @Operation(summary = "Replace the instance's data with a backup",
            description = "One of an older database version is updated on the way. Refuses one of a newer version and a "
                    + "wrong password at once. The rest is done in the background: every request is answered with 503 "
                    + "meanwhile, everybody is signed out, and the server restarts. A failure leaves the data as it "
                    + "was and is told by GET. If an older backup cannot be updated and the previous database cannot "
                    + "be put back either, the server restarts and its log names the copy.")
    @Audited(AuditAction.ADMIN_BACKUP_RESTORED)
    @RateLimited(RateLimitTier.GUESSABLE)
    @PostMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void restore(@PathVariable String id, @Valid @RequestBody RestoreRequest request) {
        audited(id);
        restores.restore(id, request.password(), findLoggedInUser().map(CookpalUser::getEmailAddress).orElse(null));
    }

    @Operation(summary = "Start sending a backup to the server")
    @NotAudited
    @PostMapping("/uploads")
    @ResponseStatus(HttpStatus.CREATED)
    public BackupUploadResponse startUpload() throws IOException {
        return new BackupUploadResponse(uploads.start());
    }

    @Operation(summary = "Send the next piece of a backup")
    @NotAudited
    @PutMapping(path = "/uploads/{id}", consumes = MediaType.APPLICATION_OCTET_STREAM_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void uploadPiece(@PathVariable UUID id, @RequestParam long offset, InputStream piece) throws IOException {
        uploads.append(id, offset, piece);
    }

    @Operation(summary = "Add the backup sent to the stored ones", description = "Refuses a file that is no backup.")
    @Audited(AuditAction.ADMIN_BACKUP_UPLOADED)
    @PostMapping("/uploads/{id}/complete")
    public BackupsResponse.Backup completeUpload(@PathVariable UUID id) throws IOException {
        return BackupsResponse.Backup.of(uploads.complete(id), backups.schemaVersion());
    }

    protected List<StoredBackup> offered() {
        return store.list();
    }

    /** With its content, and for an export whose data it holds, in the audit entry. */
    protected StoredBackup audited(String id) {
        var backup = store.get(id);
        audit.put(AuditDetail.BACKUP_CONTENT, backup.manifest().content());
        audit.target(backup.manifest().userId());
        return backup;
    }
}
