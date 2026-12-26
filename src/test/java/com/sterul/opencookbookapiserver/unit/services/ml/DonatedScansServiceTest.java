package com.sterul.opencookbookapiserver.unit.services.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.ml.MlErasedAccount;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.repositories.MlErasedAccountRepository;
import com.sterul.opencookbookapiserver.services.AccountDeletedEvent;
import com.sterul.opencookbookapiserver.services.mail.MailAvailability;
import com.sterul.opencookbookapiserver.services.ml.DonatedScansService;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemProxy;
import com.sterul.opencookbookapiserver.services.ml.MlUnavailableException;

class DonatedScansServiceTest {

    private static final long ANNAS_ID = 17;
    private static final String ADDRESS = "anna@cookpal.invalid";
    private static final MlErasedAccount TO_DELETE = new MlErasedAccount(ANNAS_ID, null);
    private static final MlErasedAccount TO_KEEP = new MlErasedAccount(ANNAS_ID, ADDRESS);

    private final MlErasedAccountRepository erasedAccounts = mock(MlErasedAccountRepository.class);
    private final MlSubsystemProxy proxy = mock(MlSubsystemProxy.class);
    private final MailAvailability mail = mock(MailAvailability.class);
    private final DonatedScansService cut = new DonatedScansService(erasedAccounts, proxy, mail);

    private final CookpalUser anna = new CookpalUser();

    @BeforeEach
    void annaDonatedAndHasAConfirmedAddress() {
        anna.setUserId(ANNAS_ID);
        anna.setEmailAddress(ADDRESS);
        anna.setActivated(true);
        when(mail.isEnabled()).thenReturn(true);
        when(proxy.donationDeletionPage(ANNAS_ID)).thenReturn(Optional.of("https://scans.example/"));
    }

    @ParameterizedTest(name = "keeps scans: {0}, activated: {1}, mail: {2}")
    @CsvSource({
            "true,  true,  true,  anna@cookpal.invalid",
            "false, true,  true,  ",
            "true,  false, true,  ",
            "true,  true,  false, ",
    })
    void theAddressIsOnlyNotedWhenScansStayAndItIsConfirmed(boolean keepsScans, boolean activated,
            boolean mailEnabled, String noted) {
        anna.setActivated(activated);
        when(mail.isEnabled()).thenReturn(mailEnabled);

        cut.noteDown(new AccountDeletedEvent(anna, Locale.GERMAN, false, keepsScans));

        verify(erasedAccounts).save(new MlErasedAccount(ANNAS_ID, noted));
    }

    @Test
    void scansThatDoNotStayAreDeleted() {
        when(erasedAccounts.findAll()).thenReturn(List.of(TO_DELETE));

        cut.reportErasedAccounts();

        verify(proxy).deleteTrainingData(ANNAS_ID);
        verify(erasedAccounts).delete(TO_DELETE);
    }

    @Test
    void scansThatStayAreHandedOverWithTheAddress() {
        when(erasedAccounts.findAll()).thenReturn(List.of(TO_KEEP));

        cut.reportErasedAccounts();

        verify(proxy).keepTrainingData(ANNAS_ID, ADDRESS);
        verify(proxy, never()).deleteTrainingData(anyLong());
        verify(erasedAccounts).delete(TO_KEEP);
    }

    @Test
    void theAddressOfSomebodyWhoDonatedNothingIsNotHandedOver() {
        when(erasedAccounts.findAll()).thenReturn(List.of(TO_KEEP));
        when(proxy.donationDeletionPage(ANNAS_ID)).thenReturn(Optional.empty());

        cut.reportErasedAccounts();

        verify(proxy, never()).keepTrainingData(anyLong(), any());
        verify(proxy).deleteTrainingData(ANNAS_ID);
    }

    @Test
    void anUnreachableSubsystemIsToldLater() {
        when(erasedAccounts.findAll()).thenReturn(List.of(TO_DELETE));
        doThrow(new MlUnavailableException("down")).when(proxy).deleteTrainingData(ANNAS_ID);

        cut.reportErasedAccounts();

        verify(erasedAccounts, never()).delete(any());
    }

    @Test
    void anAccountTheSubsystemRefusesDoesNotKeepTheOthersWaiting() {
        var refused = new MlErasedAccount(ANNAS_ID + 1, null);
        when(erasedAccounts.findAll()).thenReturn(List.of(refused, TO_DELETE));
        doThrow(new MlSubsystemException(ApiErrorCode.SCAN_FAILED, "no")).when(proxy)
                .deleteTrainingData(refused.getUserId());

        cut.reportErasedAccounts();

        verify(erasedAccounts, never()).delete(refused);
        verify(erasedAccounts).delete(TO_DELETE);
    }

    @Test
    void anUnreachableSubsystemOffersNoDeletionPage() {
        when(proxy.donationDeletionPage(ANNAS_ID)).thenThrow(new MlUnavailableException("down"));

        assertEquals(Optional.empty(), cut.deletionPageFor(anna));
    }
}
