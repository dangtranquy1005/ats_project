package ATS.service;

import ATS.config.NlpClientProperties;
import ATS.dto.AnalyzeRequest;
import ATS.dto.AnalyzeResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CvNlpWorkerTests {

    private static final NlpClientProperties PROPERTIES = new NlpClientProperties(
            URI.create("http://localhost:8000"), Duration.ofSeconds(3), Duration.ofSeconds(30));

    private CvNlpWorker worker(TaskExecutor executor, CvProcessingTx tx, NlpClient client) {
        return new CvNlpWorker(executor, tx, client, PROPERTIES, 3, Duration.ZERO);
    }

    private CvNlpWorker worker(CvProcessingTx tx, NlpClient client) {
        return worker(Runnable::run, tx, client);
    }

    private AnalyzeRequest claimedRequest(CvProcessingTx tx) {
        AnalyzeRequest request = new AnalyzeRequest(1L, "Java", "pdf");
        request.setProcessingToken("token");
        when(tx.claimPendingRequest(1L)).thenReturn(Optional.of(request));
        return request;
    }

    // ------------------------------------------------------------------ constructor validation

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void constructor_maxAttemptsBelowOne_throwsIllegalArgument(int maxAttempts) {
        // Arrange
        TaskExecutor executor = Runnable::run;
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);

        // Act
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new CvNlpWorker(executor, tx, client, PROPERTIES, maxAttempts, Duration.ZERO));

        // Assert
        assertTrue(error.getMessage().contains("max-attempts"));
    }

    @Test
    void constructor_negativeRetryDelay_throwsIllegalArgument() {
        // Arrange
        TaskExecutor executor = Runnable::run;
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        Duration retryDelay = Duration.ofMillis(-1);

        // Act
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new CvNlpWorker(executor, tx, client, PROPERTIES, 3, retryDelay));

        // Assert
        assertTrue(error.getMessage().contains("retry-delay"));
    }

    // ------------------------------------------------------------------ retry behaviour

    @Test
    void submit_transientFailure_retriesThenSavesOnce() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        AnalyzeRequest request = claimedRequest(tx);
        AnalyzeResponse response = new AnalyzeResponse();
        when(client.analyze(request))
                .thenThrow(new NlpClientException(NlpClientException.Reason.TIMEOUT, "timeout", null, true, null))
                .thenReturn(response);

        // Act
        worker(tx, client).submit(1L);

        // Assert
        verify(client, times(2)).analyze(request);
        verify(tx, times(1)).saveResult(1L, response);
        verify(tx, never()).markFailed(any(), any(), any());
    }

    @Test
    void submit_retryableFailureExhaustsMaxAttempts_marksFailed() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        AnalyzeRequest request = claimedRequest(tx);
        when(client.analyze(request)).thenThrow(
                new NlpClientException(NlpClientException.Reason.HTTP_ERROR, "HTTP error", 503, true, null));

        // Act
        worker(tx, client).submit(1L);

        // Assert
        verify(client, times(3)).analyze(request);
        verify(tx, times(1)).markFailed(1L, "token", "HTTP error");
        verify(tx, never()).saveResult(any(), any());
    }

    @Test
    void submit_nonRetryableFailure_callsNlpOnceAndMarksFailed() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        AnalyzeRequest request = claimedRequest(tx);
        when(client.analyze(request)).thenThrow(
                new NlpClientException(NlpClientException.Reason.HTTP_ERROR, "HTTP error", 422, false, null));

        // Act
        worker(tx, client).submit(1L);

        // Assert
        verify(client, times(1)).analyze(request);
        verify(tx, times(1)).markFailed(1L, "token", "HTTP error");
        verify(tx, never()).saveResult(any(), any());
    }

    @Test
    void submit_databaseSaveFailure_doesNotRepeatHttpCall() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        AnalyzeRequest request = claimedRequest(tx);
        AnalyzeResponse response = new AnalyzeResponse();
        when(client.analyze(request)).thenReturn(response);
        doThrow(new IllegalStateException("DB")).when(tx).saveResult(1L, response);

        // Act
        worker(tx, client).submit(1L);

        // Assert
        verify(client, times(1)).analyze(request);
        verify(tx, times(1)).markFailed(eq(1L), eq("token"), contains("Không lưu được"));
    }

    // ------------------------------------------------------------------ claim / executor guards

    @Test
    void submit_noPendingClaim_doesNotCallNlp() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        when(tx.claimPendingRequest(1L)).thenReturn(Optional.empty());

        // Act
        worker(tx, client).submit(1L);

        // Assert
        verifyNoInteractions(client);
        verify(tx, never()).saveResult(any(), any());
        verify(tx, never()).markFailed(any(), any(), any());
    }

    @Test
    void submit_rejectedExecutor_neverClaimsRequest() {
        // Arrange
        TaskExecutor executor = mock(TaskExecutor.class);
        doThrow(new TaskRejectedException("full")).when(executor).execute(any());
        CvProcessingTx tx = mock(CvProcessingTx.class);

        // Act
        assertDoesNotThrow(() -> worker(executor, tx, mock(NlpClient.class)).submit(2L));

        // Assert
        verify(tx, never()).claimPendingRequest(anyLong());
    }

    @Test
    void process_claimThrows_doesNotPropagate() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        NlpClient client = mock(NlpClient.class);
        when(tx.claimPendingRequest(1L)).thenThrow(new IllegalStateException("DB"));

        // Act
        assertDoesNotThrow(() -> worker(tx, client).process(1L));

        // Assert
        verifyNoInteractions(client);
    }

    // ------------------------------------------------------------------ scheduled resume

    @Test
    void resumePending_staleLease_resetsProcessingState() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        when(tx.findStalePendingIds(any())).thenReturn(List.of());
        when(tx.claimPendingRequest(anyLong())).thenReturn(Optional.empty());

        // Act
        worker(tx, mock(NlpClient.class)).resumePending();

        // Assert
        verify(tx, times(1)).resetStaleProcessing(any(Instant.class));
        verify(tx, never()).claimPendingRequest(anyLong());
    }

    @Test
    void resumePending_moreThanTwentyCandidates_submitsAtMostTwenty() {
        // Arrange
        CvProcessingTx tx = mock(CvProcessingTx.class);
        List<Long> staleIds = LongStream.rangeClosed(1, 25).boxed().toList();
        when(tx.findStalePendingIds(any())).thenReturn(staleIds);
        when(tx.claimPendingRequest(anyLong())).thenReturn(Optional.empty());

        // Act
        worker(tx, mock(NlpClient.class)).resumePending();

        // Assert
        verify(tx, times(20)).claimPendingRequest(anyLong());
    }
}
