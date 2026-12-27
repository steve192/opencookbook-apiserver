package com.sterul.opencookbookapiserver.controllers.setup;

import java.util.List;

import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sterul.opencookbookapiserver.controllers.backup.BackupRestoreController;
import com.sterul.opencookbookapiserver.services.SignedInUserService;
import com.sterul.opencookbookapiserver.services.audit.AuditContext;
import com.sterul.opencookbookapiserver.services.backup.BackupJobs;
import com.sterul.opencookbookapiserver.services.backup.BackupService;
import com.sterul.opencookbookapiserver.services.backup.BackupStore;
import com.sterul.opencookbookapiserver.services.backup.BackupUploads;
import com.sterul.opencookbookapiserver.services.backup.RestoreService;
import com.sterul.opencookbookapiserver.services.backup.StoredBackup;
import com.sterul.opencookbookapiserver.services.instance.SetupService;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Open to anybody, as the setup is: whoever comes first could just as well make themselves the administrator. */
@RestController
@RequestMapping(SetupPaths.BACKUPS)
@Tag(name = "Setup")
public class SetupBackupController extends BackupRestoreController {

    private final SetupService setupService;

    public SetupBackupController(BackupStore store, BackupJobs jobs, BackupService backups, BackupUploads uploads,
            RestoreService restores, AuditContext audit, SignedInUserService signedInUser, SetupService setupService) {
        super(store, jobs, backups, uploads, restores, audit, signedInUser);
        this.setupService = setupService;
    }

    /** Before every endpoint, the inherited ones too. */
    @ModelAttribute
    void requireNotSetUp() {
        setupService.requireNotSetUp();
    }

    /** Without the exports, which tell whose data was asked for. */
    @Override
    protected List<StoredBackup> offered() {
        return super.offered().stream().filter(backup -> backup.manifest().content().isRestorable()).toList();
    }
}
