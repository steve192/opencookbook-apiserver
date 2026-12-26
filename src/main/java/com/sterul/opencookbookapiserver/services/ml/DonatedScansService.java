package com.sterul.opencookbookapiserver.services.ml;

import java.util.Optional;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.sterul.opencookbookapiserver.configurations.ml.ConditionalOnMlConfigured;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.ml.MlErasedAccount;
import com.sterul.opencookbookapiserver.repositories.MlErasedAccountRepository;
import com.sterul.opencookbookapiserver.services.AccountDeletedEvent;
import com.sterul.opencookbookapiserver.services.mail.MailAvailability;

import lombok.extern.slf4j.Slf4j;

/**
 * What becomes of the scans at the subsystem when an account is deleted. Noted down first, so that an
 * unreachable subsystem neither blocks the deletion of an account nor keeps data it should not.
 */
@Service
@ConditionalOnMlConfigured
@Slf4j
public class DonatedScansService {

    private final MlErasedAccountRepository erasedAccounts;
    private final MlSubsystemProxy proxy;
    private final MailAvailability mail;

    public DonatedScansService(MlErasedAccountRepository erasedAccounts, MlSubsystemProxy proxy,
            MailAvailability mail) {
        this.erasedAccounts = erasedAccounts;
        this.proxy = proxy;
        this.mail = mail;
    }

    /**
     * Where somebody can delete their donated scans once their account is gone. Empty when they donated
     * nothing, when the scans cannot stay without the account, and when the subsystem does not answer.
     */
    public Optional<String> deletionPageFor(CookpalUser user) {
        if (!hasConfirmedAddress(user)) {
            return Optional.empty();
        }
        try {
            return proxy.donationDeletionPage(user.getUserId());
        } catch (MlSubsystemException e) {
            log.warn("Could not find out whether user {} donated scans: {}", user.getUserId(), e.getMessage());
            return Optional.empty();
        }
    }

    /** Part of the transaction that deletes the account. */
    @EventListener
    public void noteDown(AccountDeletedEvent deleted) {
        var user = deleted.user();
        var keepsScans = deleted.keepsDonatedScans() && hasConfirmedAddress(user);
        erasedAccounts.save(new MlErasedAccount(user.getUserId(), keepsScans ? user.getEmailAddress() : null));
    }

    /** Not @Transactional on purpose: the http calls would hold a connection. */
    public void reportErasedAccounts() {
        for (var account : erasedAccounts.findAll()) {
            try {
                report(account);
                erasedAccounts.delete(account);
            } catch (MlUnavailableException e) {
                log.warn("The subsystem does not know yet that accounts were deleted, trying again later: {}",
                        e.getMessage());
                return;
            } catch (MlSubsystemException e) {
                log.error("The subsystem refused to hear that account {} was deleted, trying again later: {}",
                        account.getUserId(), e.getMessage());
            }
        }
    }

    /** The address leaves this server only for somebody who donated. */
    private void report(MlErasedAccount account) {
        var submitter = account.getUserId();
        if (account.getEmailAddress() != null && proxy.donationDeletionPage(submitter).isPresent()) {
            proxy.keepTrainingData(submitter, account.getEmailAddress());
        } else {
            proxy.deleteTrainingData(submitter);
        }
    }

    /** Only a mail to the right address lets somebody delete their scans later. */
    private boolean hasConfirmedAddress(CookpalUser user) {
        return mail.isEnabled() && user.isActivated();
    }
}
