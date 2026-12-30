package com.sterul.opencookbookapiserver.unit.services.ml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import com.sterul.opencookbookapiserver.configurations.OpencookbookConfiguration;
import com.sterul.opencookbookapiserver.entities.account.CookpalUser;
import com.sterul.opencookbookapiserver.entities.ml.MlJob;
import com.sterul.opencookbookapiserver.entities.ml.MlJobStatus;
import com.sterul.opencookbookapiserver.services.exceptions.ElementNotFound;
import com.sterul.opencookbookapiserver.repositories.MlJobRepository;
import com.sterul.opencookbookapiserver.services.ml.MlAvailabilityService;
import com.sterul.opencookbookapiserver.services.ml.MlJobService;
import com.sterul.opencookbookapiserver.services.ml.MlJobTypes;
import com.sterul.opencookbookapiserver.services.ml.ScanAllowance;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemException;
import com.sterul.opencookbookapiserver.services.ml.MlSubsystemProxy;
import com.sterul.opencookbookapiserver.services.ml.MlUnavailableException;
import com.sterul.opencookbookapiserver.errors.ApiErrorCode;
import com.sterul.opencookbookapiserver.services.ml.RecipeOcrPayload;
import com.sterul.opencookbookapiserver.unit.MovableClock;

/**
 * The cookpal side of a job, with the subsystem replaced by a mock.
 *
 * What matters here is what happens when the other service misbehaves: the job must never be
 * left in a state the app can wait on for ever, and a subsystem that is merely unreachable for
 * a moment must not turn into a pile of failed jobs.
 */
class MlJobServiceTest {

    private static final long OWNER_ID = 17;
    private static final String REMOTE_ID = "b6f4e2a0-0000-0000-0000-000000000001";

    private final MovableClock clock = new MovableClock(Instant.parse("2026-09-02T10:00:00Z"));
    private final MlJobRepository repository = mock(MlJobRepository.class);
    private final MlSubsystemProxy proxy = mock(MlSubsystemProxy.class);
    private final MlAvailabilityService availability = mock(MlAvailabilityService.class);
    private final OpencookbookConfiguration configuration = new OpencookbookConfiguration();
    private final CookpalUser owner = new CookpalUser();

    private MlJobService cut;

    @BeforeEach
    void setUp() throws MlUnavailableException {
        configuration.getMl().setServiceUrl("http://ml:8000");
        configuration.getMl().setJobTimeoutSeconds(300);
        configuration.getMl().setJobsPerUserPerDay(2);
        when(repository.save(any(MlJob.class))).thenAnswer(call -> call.getArgument(0));
        owner.setUserId(OWNER_ID);
        cut = new MlJobService(repository, proxy, availability, configuration, clock);
    }

    @Test
    void anAllowanceResetLeavesTheScansAndStopsThemCounting() {
        // The record of what was run should survive an operator granting an exception.
        var counted = List.of(MlJob.builder().id("a").owner(owner).build(),
                MlJob.builder().id("b").owner(owner).build());
        when(repository.findUsageSince(eq(owner), any()))
                .thenReturn(counted);

        var reset = cut.resetQuota(owner);

        assertEquals(2, reset);
        counted.forEach(job -> assertFalse(job.isCountsTowardsQuota()));
        verify(repository).saveAll(counted);
        verify(repository, never()).delete(any());
    }

    @Test
    void aResetAllowanceLetsSomebodyScanAgain() {
        // The point of the feature: the count is what has to change, not just a flag.
        when(repository.countUsageSince(eq(owner), any(), any()))
                .thenReturn(2L, 0L);
        assertThrows(MlSubsystemException.class,
                this::submitRecipeOcr);
        when(repository.findUsageSince(eq(owner), any()))
                .thenReturn(List.of(MlJob.builder().id("a").owner(owner).build()));
        when(submitted()).thenReturn(REMOTE_ID);

        cut.resetQuota(owner);

        var job = submitRecipeOcr();
        assertEquals(REMOTE_ID, job.getRemoteJobId());
    }

    @Test
    void aScanCountsTowardsTheAllowanceUnlessItHasBeenReset() {
        assertTrue(MlJob.builder().id("a").build().isCountsTowardsQuota());
    }

    @Test
    void anIngredientPhotographSharesTheAllowanceAndIsNeverDonated() {
        var photograph = new MockMultipartFile("image", new byte[] {1});
        when(submitted()).thenReturn(REMOTE_ID);

        var job = cut.submitIngredientScan(owner, photograph);

        assertEquals(MlJobTypes.INGREDIENT_SCAN, job.getJobType());
        verify(proxy).submit(eq(MlJobTypes.INGREDIENT_SCAN), any(), eq(List.of(photograph)), eq(false),
                eq(OWNER_ID));

        when(repository.countUsageSince(eq(owner), any(), any())).thenReturn(2L);
        assertThrows(MlSubsystemException.class, () -> cut.submitIngredientScan(owner, photograph));
    }

    @Test
    void aNutritionLabelHasItsOwnAllowanceAndIsNeverDonated() {
        var photograph = new MockMultipartFile("image", new byte[] {1});
        configuration.getMl().getPackageScan().setJobsPerUserPerDay(1);
        when(submitted()).thenReturn(REMOTE_ID);
        when(repository.countUsageSince(eq(owner), eq(ScanAllowance.SCANS.jobTypes()), any())).thenReturn(2L);

        var job = cut.submitNutritionLabel(owner, photograph);

        assertEquals(MlJobTypes.NUTRITION_LABEL, job.getJobType());
        verify(proxy).submit(eq(MlJobTypes.NUTRITION_LABEL), any(), eq(List.of(photograph)), eq(false),
                eq(OWNER_ID));

        when(repository.countUsageSince(eq(owner), eq(ScanAllowance.PACKAGES.jobTypes()), any()))
                .thenReturn(1L);
        assertThrows(MlSubsystemException.class, () -> cut.submitNutritionLabel(owner, photograph));
    }

    @Test
    void theFrontOfAPackageGoesWithItsBarcodeAndSharesTheAllowanceOfNutritionLabels() {
        var photograph = new MockMultipartFile("image", new byte[] {1});
        configuration.getMl().getPackageScan().setJobsPerUserPerDay(1);
        when(submitted()).thenReturn(REMOTE_ID);

        cut.submitPackageFront(owner, photograph, "4000001000004");
        verify(proxy).submit(MlJobTypes.PACKAGE_FRONT, Map.of("barcode", "4000001000004"), List.of(photograph), false,
                OWNER_ID);
        cut.submitPackageFront(owner, photograph, null);
        verify(proxy).submit(MlJobTypes.PACKAGE_FRONT, Map.of(), List.of(photograph), false, OWNER_ID);

        when(repository.countUsageSince(eq(owner), eq(ScanAllowance.PACKAGES.jobTypes()), any())).thenReturn(1L);
        assertThrows(MlSubsystemException.class, () -> cut.submitPackageFront(owner, photograph, null));
    }

    @Test
    void aSubmittedJobRemembersTheSubsystemsIdForIt() {
        when(submitted()).thenReturn(REMOTE_ID);

        var job = submitRecipeOcr();

        assertEquals(REMOTE_ID, job.getRemoteJobId());
        assertEquals(MlJobStatus.QUEUED, job.getStatus());
        verify(availability).reportReachable();
    }

    @Test
    void aUserWhoHasUsedTodaysAllowanceIsRefusedBeforeAnythingIsUploaded() {
        when(repository.countUsageSince(eq(owner), any(), any()))
                .thenReturn(2L);

        var thrown = assertThrows(MlSubsystemException.class,
                this::submitRecipeOcr);

        assertEquals(ApiErrorCode.SCAN_DAILY_LIMIT_REACHED, thrown.getErrorCode());
        verify(proxy, never()).submit(anyString(), any(),
                anyList(), anyBoolean(), anyLong());
        verify(repository, never()).save(any(MlJob.class));
    }

    @Test
    void theAllowanceIsCountedFromTheStartOfTheDay() {
        when(submitted()).thenReturn(REMOTE_ID);

        submitRecipeOcr();

        verify(repository).countUsageSince(owner, ScanAllowance.SCANS.jobTypes(),
                Instant.parse("2026-09-02T00:00:00Z"));
    }

    @Test
    void anAllowanceOfZeroMeansUnlimited() {
        configuration.getMl().setJobsPerUserPerDay(0);
        when(repository.countUsageSince(eq(owner), any(), any())).thenReturn(9999L);
        when(submitted()).thenReturn(REMOTE_ID);

        assertEquals(REMOTE_ID,
                submitRecipeOcr()
                        .getRemoteJobId());
    }

    @Test
    void aRefusedSubmissionLeavesAFailedJobRatherThanOneThatWaitsForEver() {
        when(submitted())
                .thenThrow(new MlSubsystemException(ApiErrorCode.SCAN_IMAGE_TOO_LARGE, "too big"));

        assertThrows(MlSubsystemException.class,
                this::submitRecipeOcr);

        var saved = savedJob();
        assertEquals(MlJobStatus.FAILED, saved.getStatus());
        assertEquals("SCAN_IMAGE_TOO_LARGE", saved.getErrorCode());
        assertEquals(clock.instant(), saved.getFinishedAt());
    }

    @Test
    void aScanTheSubsystemNeverTookOnDoesNotCostSomebodyTheirDay() {
        // The allowance rations the instance's allowance with the subsystem, and a submission
        // that never arrived spent none of it.
        when(submitted()).thenThrow(new MlUnavailableException("down"));

        assertThrows(MlUnavailableException.class,
                this::submitRecipeOcr);

        assertFalse(savedJob().isCountsTowardsQuota());
    }

    @Test
    void aScanTheSubsystemDidTakeOnAndThenFailedStillCounts() {
        // It reached the worker, so it cost the instance something.
        var job = queuedJob();
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        when(proxy.fetch(REMOTE_ID)).thenReturn(new MlSubsystemProxy.MlJobState(
                REMOTE_ID, MlJobStatus.FAILED, null, "OCR_NO_TEXT_FOUND", "nothing", false, null, false));

        cut.refreshUnfinishedJobs();

        assertTrue(job.isCountsTowardsQuota());
    }

    @Test
    void anUnreachableSubsystemIsRememberedSoTheFeatureCanSwitchItselfOff() {
        when(submitted()).thenThrow(new MlUnavailableException("down"));

        assertThrows(MlUnavailableException.class,
                this::submitRecipeOcr);

        verify(availability).reportUnreachable();
    }

    @Test
    void aFinishedJobTakesOnTheSubsystemsResult() {
        var job = queuedJob();
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        when(proxy.fetch(REMOTE_ID)).thenReturn(new MlSubsystemProxy.MlJobState(
                REMOTE_ID, MlJobStatus.COMPLETED, "{\"title\":{}}", null, null, false, null, false));

        cut.refreshUnfinishedJobs();

        assertEquals(MlJobStatus.COMPLETED, job.getStatus());
        assertEquals("{\"title\":{}}", job.getResult());
        assertEquals(clock.instant(), job.getFinishedAt());
    }

    @Test
    void aWaitingJobRemembersHowFarBackInTheQueueItIs() {
        // So that waiting can say something better than "please wait".
        var job = queuedJob();
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        when(proxy.fetch(REMOTE_ID)).thenReturn(new MlSubsystemProxy.MlJobState(
                REMOTE_ID, MlJobStatus.QUEUED, null, null, null, false, 4, false));

        cut.refreshUnfinishedJobs();

        assertEquals(4, job.getQueuePosition());
        assertNull(job.getFinishedAt());
    }

    @Test
    void aRunningJobSaysWhetherItReadsHandwritingAndNoLongerClaimsAQueuePosition() {
        var job = queuedJob();
        job.setQueuePosition(4);
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        when(proxy.fetch(REMOTE_ID)).thenReturn(new MlSubsystemProxy.MlJobState(
                REMOTE_ID, MlJobStatus.PROCESSING, null, null, null, false, null, true));

        cut.refreshUnfinishedJobs();

        assertNull(job.getQueuePosition());
        assertTrue(job.isReadingHandwriting());
    }

    @Test
    void aBrieflyUnreachableSubsystemDoesNotFailTheJob() {
        var job = queuedJob();
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        when(proxy.fetch(REMOTE_ID))
                .thenThrow(new MlUnavailableException("down"));

        cut.refreshUnfinishedJobs();

        assertEquals(MlJobStatus.QUEUED, job.getStatus());
        assertNull(job.getFinishedAt());
        verify(availability).reportUnreachable();
    }

    @Test
    void aJobTheSubsystemNeverFinishesIsEventuallyAbandoned() {
        var job = queuedJob();
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));
        clock.advanceBy(Duration.ofSeconds(301));

        cut.refreshUnfinishedJobs();

        assertEquals(MlJobStatus.FAILED, job.getStatus());
        assertEquals("SCAN_TIMED_OUT", job.getErrorCode());
        verify(proxy, never()).fetch(anyString());
        verify(proxy).cancel(REMOTE_ID);
    }

    @Test
    void aSubmissionThatNeverGotAnIdIsNotAskedAbout() {
        var job = queuedJob();
        job.setRemoteJobId(null);
        when(repository.findByStatusIn(anyList())).thenReturn(List.of(job));

        cut.refreshUnfinishedJobs();

        verify(proxy, never()).fetch(anyString());
        assertEquals(MlJobStatus.QUEUED, job.getStatus());
    }

    @Test
    void cancellingTellsTheSubsystemAndClosesTheJob() {
        var job = queuedJob();
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));

        cut.cancel(owner, "job-1");

        verify(proxy).cancel(REMOTE_ID);
        assertEquals(MlJobStatus.CANCELLED, job.getStatus());
    }

    @Test
    void cancellingWhatHasJustFinishedAtTheSubsystemStillClosesTheJob() {
        var job = queuedJob();
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));
        doThrow(new MlSubsystemException(ApiErrorCode.SCAN_FAILED, "already completed")).when(proxy).cancel(REMOTE_ID);

        cut.cancel(owner, "job-1");

        assertEquals(MlJobStatus.CANCELLED, job.getStatus());
    }

    @Test
    void cancellingReportsAnUnreachableSubsystem() {
        var job = queuedJob();
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));
        doThrow(new MlUnavailableException("down")).when(proxy).cancel(REMOTE_ID);

        assertThrows(MlUnavailableException.class, () -> cut.cancel(owner, "job-1"));
        assertEquals(MlJobStatus.QUEUED, job.getStatus());
    }

    @Test
    void cancellingSomethingAlreadyFinishedDoesNothing() {
        var job = queuedJob();
        job.setStatus(MlJobStatus.COMPLETED);
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));

        cut.cancel(owner, "job-1");

        verify(proxy, never()).cancel(anyString());
        assertEquals(MlJobStatus.COMPLETED, job.getStatus());
    }

    @Test
    void correctingAScanReplacesItsResultWithoutStartingAnotherJob() {
        var job = queuedJob();
        job.setStatus(MlJobStatus.COMPLETED);
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));
        when(proxy.refine(eq(REMOTE_ID), anyMap())).thenReturn(new MlSubsystemProxy.MlJobState(
                REMOTE_ID, MlJobStatus.COMPLETED, "{\"corrected\":true}", null, null, false, null, false));

        var refined = cut.refine(owner, "job-1",
                Map.of("blocks", Collections.singletonMap("steps", null)));

        assertEquals("{\"corrected\":true}", refined.getResult());
        verify(proxy, never()).submit(anyString(), any(),
                anyList(), anyBoolean(), anyLong());
    }

    @Test
    void aScanThatNeverReachedTheSubsystemCannotBeCorrected() {
        var job = queuedJob();
        job.setRemoteJobId(null);
        when(repository.findByIdAndOwner("job-1", owner)).thenReturn(Optional.of(job));

        assertThrows(ElementNotFound.class, () -> cut.refine(owner, "job-1", Map.of()));
    }

    @Test
    void withdrawingConsentIsForwardedForTheirAccount() {
        when(proxy.deleteTrainingData(OWNER_ID)).thenReturn(3);

        assertEquals(3, cut.deleteTrainingData(owner));
    }

    /** The submission these tests make; none of them varies its arguments. */
    private MlJob submitRecipeOcr() {
        return cut.submitRecipeOcr(owner, List.of(), new RecipeOcrPayload(), false);
    }

    /** The submission call, which every one of these tests stubs the same way. */
    private String submitted() {
        return proxy.submit(anyString(), any(), anyList(),
                anyBoolean(), anyLong());
    }

    private MlJob queuedJob() {
        var job = MlJob.builder()
                .id("job-1")
                .owner(owner)
                .jobType(MlJobTypes.RECIPE_OCR)
                .status(MlJobStatus.QUEUED)
                .remoteJobId(REMOTE_ID)
                .build();
        job.setCreatedOn(clock.instant());
        return job;
    }

    private MlJob savedJob() {
        var captor = ArgumentCaptor.forClass(MlJob.class);
        verify(repository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }
}
