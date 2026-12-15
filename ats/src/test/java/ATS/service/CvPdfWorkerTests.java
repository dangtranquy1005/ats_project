package ATS.service;

import ATS.repository.CVRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.data.domain.Pageable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CvPdfWorkerTests {

    private final CvUploadTransactions tx = mock(CvUploadTransactions.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final PdfTextExtractor extractor = mock(PdfTextExtractor.class);
    private final CVRepository cvs = mock(CVRepository.class);
    private final CvNlpWorker nlp = mock(CvNlpWorker.class);
    private final CvUploadTransactions.PdfTask task = new CvUploadTransactions.PdfTask(1L, "cv.pdf", "token");

    private CvPdfWorker worker() {
        return new CvPdfWorker(Runnable::run, tx, storage, extractor, cvs, nlp);
    }

    private void claimTask() {
        when(tx.claim(1L)).thenReturn(Optional.of(task));
        when(storage.getFile("cv.pdf")).thenReturn(new ByteArrayInputStream(new byte[]{1}));
    }

    // ------------------------------------------------------------------ success path

    @Test
    void submit_extractedText_finishesPdfThenHandsOffToNlp() {
        // Arrange
        claimTask();
        when(extractor.extractText(any(InputStream.class))).thenReturn("Java developer");

        // Act
        worker().submit(1L);

        // Assert
        InOrder order = inOrder(tx, nlp);
        order.verify(tx).finishPdf(task, "Java developer");
        order.verify(nlp).submit(1L);
        verify(tx, never()).failPdf(any(), any());
    }

    @Test
    void submit_successfulParse_closesStorageStream() throws Exception {
        // Arrange
        claimTask();
        InputStream stream = mock(InputStream.class);
        when(storage.getFile("cv.pdf")).thenReturn(stream);
        when(extractor.extractText(stream)).thenReturn("Java developer");

        // Act
        worker().submit(1L);

        // Assert
        verify(stream, times(1)).close();
    }

    // ------------------------------------------------------------------ failure paths

    @Test
    void submit_malformedPdf_recordsFailureAndRetainsFile() {
        // Arrange
        claimTask();
        when(extractor.extractText(any(InputStream.class)))
                .thenThrow(new PdfTextExtractor.PdfExtractionException("PDF lỗi"));

        // Act
        worker().submit(1L);

        // Assert
        verify(tx).failPdf(task, "PDF lỗi");
        verify(storage, never()).deleteFile(any());
        verify(tx, never()).finishPdf(any(), any());
        verifyNoInteractions(nlp);
    }

    @Test
    void submit_blankText_recordsScannedImageFailure() {
        // Arrange
        claimTask();
        when(extractor.extractText(any(InputStream.class))).thenReturn("   ");

        // Act
        worker().submit(1L);

        // Assert
        verify(tx).failPdf(task, "PDF không có đủ văn bản đọc được hoặc là ảnh scan");
        verify(tx, never()).finishPdf(any(), any());
        verifyNoInteractions(nlp);
    }

    @Test
    void submit_storageReadFailure_usesGenericMessage() {
        // Arrange
        when(tx.claim(1L)).thenReturn(Optional.of(task));
        when(storage.getFile("cv.pdf")).thenThrow(new RuntimeException("kho lỗi"));

        // Act
        worker().submit(1L);

        // Assert
        verify(tx).failPdf(task, "Không đọc được PDF từ kho lưu trữ, vui lòng thử lại");
        verify(tx, never()).finishPdf(any(), any());
    }

    @Test
    void submit_noPendingPdf_skipsStorageEntirely() {
        // Arrange
        when(tx.claim(1L)).thenReturn(Optional.empty());

        // Act
        worker().submit(1L);

        // Assert
        verifyNoInteractions(storage, extractor, nlp);
        verify(tx, never()).failPdf(any(), any());
    }

    @Test
    void submit_claimThrows_doesNotPropagate() {
        // Arrange
        when(tx.claim(1L)).thenThrow(new IllegalStateException("DB"));

        // Act / Assert
        assertDoesNotThrow(() -> worker().submit(1L));
        verifyNoInteractions(storage, nlp);
    }

    @Test
    void submit_rejectedExecutor_leavesCommittedCvForPoller() {
        // Arrange
        TaskExecutor executor = mock(TaskExecutor.class);
        doThrow(new TaskRejectedException("full")).when(executor).execute(any());
        CvPdfWorker worker = new CvPdfWorker(executor, tx, mock(FileStorageService.class),
                mock(PdfTextExtractor.class), mock(CVRepository.class), mock(CvNlpWorker.class));

        // Act / Assert
        assertDoesNotThrow(() -> worker.submit(1L));
        verifyNoInteractions(tx);
    }

    // ------------------------------------------------------------------ scheduled resume

    @Test
    void resumePending_staleAndPendingCvs_recoversAndSubmits() {
        // Arrange
        when(cvs.findStalePdfIds(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of(7L, 8L));
        when(cvs.findPendingPdfIds(any(Pageable.class))).thenReturn(List.of(9L));
        when(tx.claim(9L)).thenReturn(Optional.empty());

        // Act
        worker().resumePending();

        // Assert
        verify(tx, times(1)).recover(eq(7L), any(LocalDateTime.class));
        verify(tx, times(1)).recover(eq(8L), any(LocalDateTime.class));
        verify(tx, times(1)).claim(9L);
    }

    @Test
    void resumePending_noStaleOrPendingCvs_doesNothing() {
        // Arrange
        when(cvs.findStalePdfIds(any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of());
        when(cvs.findPendingPdfIds(any(Pageable.class))).thenReturn(List.of());

        // Act
        worker().resumePending();

        // Assert
        verifyNoInteractions(tx);
    }
}
