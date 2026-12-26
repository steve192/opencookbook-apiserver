package com.sterul.opencookbookapiserver.services;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.sterul.opencookbookapiserver.services.mail.MailAvailability;
import com.sterul.opencookbookapiserver.services.ml.DonatedScansService;

import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends the mail only once the deletion is committed, so that a slow mail server neither holds
 * the transaction open nor announces a deletion that was rolled back.
 */
@Component
@Slf4j
public class AccountDeletedMailer {

    private final EmailService emailService;
    private final MailAvailability mail;
    private final Optional<DonatedScansService> donatedScans;

    public AccountDeletedMailer(EmailService emailService, MailAvailability mail,
            Optional<DonatedScansService> donatedScans) {
        this.emailService = emailService;
        this.mail = mail;
        this.donatedScans = donatedScans;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void tellOwner(AccountDeletedEvent deleted) {
        var user = deleted.user();
        // Somebody who never confirmed the address never used the account either.
        if (!mail.isEnabled() || (deleted.forInactivity() && !user.isActivated())) {
            return;
        }
        var donatedScansPage = donatedScans.filter(service -> deleted.keepsDonatedScans())
                .flatMap(service -> service.deletionPageFor(user));
        try {
            emailService.sendAccountDeletedMail(user.getEmailAddress(), deleted.language(), deleted.forInactivity(),
                    donatedScansPage);
        } catch (MessagingException e) {
            log.error("Error sending account deletion mail to user {}, ignoring", user.getUserId(), e);
        }
    }
}
