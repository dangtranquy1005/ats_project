package ATS.service;

import ATS.repository.PendingUploadCleanupRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link UploadCleanupWorker}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class UploadCleanupWorkerTests {

    private CvUploadTransactions transactions;
    private FileStorageService storage;
    private PendingUploadCleanupRepository pending;
    private UploadCleanupWorker worker;

    @BeforeEach
    void setUp() {
        transactions = mock(CvUploadTransactions.class);
        storage = mock(FileStorageService.class);
        pending = mock(PendingUploadCleanupRepository.class);
        worker = new UploadCleanupWorker(transactions, storage, pending);
    }

    @Test
    void delete_StorageSucceeds_DeletesFileAndFinishesCleanup() {
        // Arrange
        when(transactions.claimCleanup("ok.pdf", true)).thenReturn(Optional.of("t1"));

        // Act
        worker.delete("ok.pdf", true);

        // Assert
        verify(storage).deleteFile("ok.pdf");
        verify(transactions).finishCleanup("ok.pdf", "t1", true);
    }

    @Test
    void delete_StorageThrows_DoesNotThrowAndFinishesCleanupAsFailure() {
        // Arrange
        when(transactions.claimCleanup("fail.pdf", false)).thenReturn(Optional.of("t2"));
        doThrow(new RuntimeException("MinIO down")).when(storage).deleteFile("fail.pdf");

        // Act
        assertDoesNotThrow(() -> worker.delete("fail.pdf", false));

        // Assert
        verify(transactions).finishCleanup("fail.pdf", "t2", false);
    }

    @Test
    void delete_ClaimNotGranted_SkipsStorageInteraction() {
        // Arrange
        when(transactions.claimCleanup("locked.pdf", true)).thenReturn(Optional.empty());

        // Act
        worker.delete("locked.pdf", true);

        // Assert
        verifyNoInteractions(storage);
        verify(transactions, never()).finishCleanup(anyString(), anyString(), eq(true));
    }

    @Test
    void retryDue_MultiplePendingPaths_DeletesEveryDuePath() {
        // Arrange
        when(pending.findDue(any(), any())).thenReturn(List.of("a.pdf", "b.pdf"));
        when(transactions.claimCleanup(anyString(), eq(false))).thenReturn(Optional.of("tok"));

        // Act
        worker.retryDue();

        // Assert
        verify(storage).deleteFile("a.pdf");
        verify(storage).deleteFile("b.pdf");
        verify(transactions, times(2)).finishCleanup(anyString(), eq("tok"), eq(true));
    }
}
