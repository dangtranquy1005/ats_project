package ATS.service;

import ATS.repository.PendingUploadCleanupRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UploadCleanupWorkerTests {
    @Test
    void deleteRecordsSuccessAndFailureWithoutThrowing() {
        var tx = mock(CvUploadTransactions.class);
        var storage = mock(FileStorageService.class);
        var pending = mock(PendingUploadCleanupRepository.class);
        var worker = new UploadCleanupWorker(tx, storage, pending);

        when(tx.claimCleanup("ok.pdf", true)).thenReturn(Optional.of("t1"));
        worker.delete("ok.pdf", true);
        verify(storage).deleteFile("ok.pdf");
        verify(tx).finishCleanup("ok.pdf", "t1", true);

        when(tx.claimCleanup("fail.pdf", false)).thenReturn(Optional.of("t2"));
        doThrow(new RuntimeException("MinIO down")).when(storage).deleteFile("fail.pdf");
        assertDoesNotThrow(() -> worker.delete("fail.pdf", false));
        verify(tx).finishCleanup("fail.pdf", "t2", false);
    }

    @Test
    void retryDueProcessesAllDuePaths() {
        var tx = mock(CvUploadTransactions.class);
        var storage = mock(FileStorageService.class);
        var pending = mock(PendingUploadCleanupRepository.class);
        var worker = new UploadCleanupWorker(tx, storage, pending);

        when(pending.findDue(any(), any())).thenReturn(List.of("a.pdf", "b.pdf"));
        when(tx.claimCleanup(anyString(), eq(false))).thenReturn(Optional.of("tok"));
        worker.retryDue();
        verify(storage).deleteFile("a.pdf");
        verify(storage).deleteFile("b.pdf");
    }
}
