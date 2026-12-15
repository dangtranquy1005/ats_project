package ATS.service;

import ATS.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link AutoScoringWorker}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class AutoScoringWorkerTests {

    private JobRepository jobs;
    private ScoringService scoring;
    private AutoScoringWorker worker;

    @BeforeEach
    void setUp() {
        jobs = mock(JobRepository.class);
        scoring = mock(ScoringService.class);
        worker = new AutoScoringWorker(jobs, scoring);
    }

    private JobRepository.ScoringTarget target(long jobId, long userId) {
        JobRepository.ScoringTarget target = mock(JobRepository.ScoringTarget.class);
        when(target.getJobId()).thenReturn(jobId);
        when(target.getUserId()).thenReturn(userId);
        return target;
    }

    @Test
    void processPending_FirstJobFails_RetriesItOnNextRun() {
        // Arrange
        JobRepository.ScoringTarget first = target(1L, 7L);
        when(jobs.findJobsNeedingScoring(eq(ScoringService.ALGORITHM_VERSION), eq(0L), any()))
                .thenReturn(List.of(first));
        when(scoring.scorePending(1L, 7L)).thenThrow(new IllegalStateException("temporary failure"));

        // Act
        worker.processPending();
        worker.processPending();

        // Assert
        verify(scoring, times(2)).scorePending(1L, 7L);
    }

    @Test
    void processPending_SeveralJobs_ContinuesAfterFailureAndScoresEachTwice() {
        // Arrange
        JobRepository.ScoringTarget first = target(1L, 7L);
        JobRepository.ScoringTarget second = target(2L, 8L);
        when(jobs.findJobsNeedingScoring(eq(ScoringService.ALGORITHM_VERSION), eq(0L), any()))
                .thenReturn(List.of(first, second));
        when(jobs.findJobsNeedingScoring(eq(ScoringService.ALGORITHM_VERSION), eq(2L), any()))
                .thenReturn(List.of());
        when(scoring.scorePending(1L, 7L)).thenThrow(new IllegalStateException("temporary failure"));

        // Act
        worker.processPending();
        worker.processPending();

        // Assert
        verify(scoring, times(2)).scorePending(1L, 7L);
        verify(scoring, times(2)).scorePending(2L, 8L);
    }

    @Test
    void processPending_NoPendingJobs_DoesNotScoreAnything() {
        // Arrange
        when(jobs.findJobsNeedingScoring(eq(ScoringService.ALGORITHM_VERSION), eq(0L), any()))
                .thenReturn(List.of());

        // Act
        worker.processPending();

        // Assert
        verifyNoInteractions(scoring);
    }
}
