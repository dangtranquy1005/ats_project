package ATS.service;

import ATS.dto.CvStatusResponse;
import ATS.dto.CvUploadResult;
import ATS.entities.*;
import ATS.enums.CVStatus;
import ATS.enums.JobStatus;
import ATS.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CvUploadTransactionsTests {

    private final CVRepository cvs = mock(CVRepository.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final PendingUploadCleanupRepository pending = mock(PendingUploadCleanupRepository.class);
    private final CvUploadTransactions tx = new CvUploadTransactions(cvs, jobs, pending);
    private final CVs cv = new CVs();

    @BeforeEach
    void setUp() {
        cv.setCvId(1L);
        cv.setFilePath("cv.pdf");
        when(cvs.findLocked(1L)).thenReturn(Optional.of(cv));
    }

    private PendingUploadCleanup ticket(String path, LocalDateTime eligibleAt) {
        PendingUploadCleanup ticket = new PendingUploadCleanup();
        ticket.setFilePath(path);
        ticket.setEligibleAt(eligibleAt);
        return ticket;
    }

    private Job ownedJob(Long userId, JobStatus status) {
        User owner = new User();
        owner.setId(userId);
        Job job = new Job();
        job.setJobId(10L);
        job.setUser(owner);
        job.setStatus(status);
        return job;
    }

    // ------------------------------------------------------------------ transaction boundary

    @Test
    void databaseWrites_khiGhiDuLieu_yeuCauTransactionDocLap() {
        // Arrange
        Class<CvUploadTransactions> type = CvUploadTransactions.class;

        // Act
        Propagation propagation = type.getAnnotation(Transactional.class).propagation();

        // Assert
        assertEquals(Propagation.REQUIRES_NEW, propagation);
    }

    // ------------------------------------------------------------------ reserve / register

    @Test
    void reserve_khiTaoTicket_hanXuLyNamTuongLai() {
        // Arrange
        LocalDateTime before = LocalDateTime.now();

        // Act
        tx.reserve("upload.pdf");

        // Assert
        ArgumentCaptor<PendingUploadCleanup> captor = ArgumentCaptor.forClass(PendingUploadCleanup.class);
        verify(pending).save(captor.capture());
        assertEquals("upload.pdf", captor.getValue().getFilePath());
        assertTrue(captor.getValue().getEligibleAt().isAfter(before.plusMinutes(9)));
    }

    @Test
    void register_khiTicketKhongTonTai_nemIllegalState() {
        // Arrange
        when(pending.findLocked("new.pdf")).thenReturn(Optional.empty());

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> tx.register(10L, null, "new.pdf", "new.pdf"));
        verify(cvs, never()).saveAndFlush(any());
    }

    @Test
    void register_khiTicketDaCoCleanupToken_nemIllegalState() {
        // Arrange
        PendingUploadCleanup existing = ticket("new.pdf", LocalDateTime.now().plusMinutes(5));
        existing.setCleanupToken("token");
        when(pending.findLocked("new.pdf")).thenReturn(Optional.of(existing));

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> tx.register(10L, null, "new.pdf", "new.pdf"));
    }

    @Test
    void register_khiTicketQuaHan_nemIllegalState() {
        // Arrange
        when(pending.findLocked("new.pdf"))
                .thenReturn(Optional.of(ticket("new.pdf", LocalDateTime.now().minusSeconds(1))));

        // Act / Assert
        assertThrows(IllegalStateException.class, () -> tx.register(10L, null, "new.pdf", "new.pdf"));
    }

    @Test
    void register_khiKhongTimThayJob_nemNotFound() {
        // Arrange
        when(pending.findLocked("new.pdf"))
                .thenReturn(Optional.of(ticket("new.pdf", LocalDateTime.now().plusMinutes(5))));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.register(10L, null, "new.pdf", "new.pdf"));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void register_khiJobDaDong_nemConflict() {
        // Arrange
        when(pending.findLocked("new.pdf"))
                .thenReturn(Optional.of(ticket("new.pdf", LocalDateTime.now().plusMinutes(5))));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(ownedJob(2L, JobStatus.CLOSED)));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.register(10L, null, "new.pdf", "new.pdf"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(pending, never()).delete(any());
    }

    @Test
    void register_khiCoUserId_dungTruyVanTheoChuSoHuu() {
        // Arrange
        PendingUploadCleanup existing = ticket("new.pdf", LocalDateTime.now().plusMinutes(5));
        when(pending.findLocked("new.pdf")).thenReturn(Optional.of(existing));
        when(jobs.findOwnedForUpdate(10L, 2L)).thenReturn(Optional.of(ownedJob(2L, JobStatus.OPEN)));
        when(cvs.saveAndFlush(any(CVs.class))).thenAnswer(inv -> {
            CVs saved = inv.getArgument(0);
            saved.setCvId(5L);
            return saved;
        });

        // Act
        CvUploadResult result = tx.register(10L, 2L, "new.pdf", "cv.pdf");

        // Assert
        assertEquals(5L, result.getCvId());
        verify(jobs).findOwnedForUpdate(10L, 2L);
    }

    @Test
    void register_khiHopLe_taoCvPendingVaXoaTicket() {
        // Arrange
        PendingUploadCleanup existing = ticket("new.pdf", LocalDateTime.now().plusMinutes(5));
        when(pending.findLocked("new.pdf")).thenReturn(Optional.of(existing));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(ownedJob(2L, JobStatus.OPEN)));
        when(cvs.saveAndFlush(any(CVs.class))).thenAnswer(inv -> {
            CVs saved = inv.getArgument(0);
            saved.setCvId(5L);
            return saved;
        });

        // Act
        CvUploadResult result = tx.register(10L, null, "new.pdf", "cv.pdf");

        // Assert
        assertEquals(5L, result.getCvId());
        assertEquals("cv.pdf", result.getFilename());
        assertEquals("new.pdf", result.getFilePath());
        assertEquals(CVStatus.PENDING, result.getStatus());
        assertTrue(result.getSuccess());
        verify(pending).delete(existing);
        ArgumentCaptor<CVs> captor = ArgumentCaptor.forClass(CVs.class);
        verify(cvs).saveAndFlush(captor.capture());
        assertEquals("new.pdf", captor.getValue().getFilePath());
    }

    // ------------------------------------------------------------------ claim / finishPdf / failPdf

    @Test
    void claim_khiKhongTimThayCv_traVeEmpty() {
        // Arrange
        when(cvs.findLocked(2L)).thenReturn(Optional.empty());

        // Act
        Optional<CvUploadTransactions.PdfTask> task = tx.claim(2L);

        // Assert
        assertTrue(task.isEmpty());
    }

    @Test
    void claim_khiCvDaCoVanBan_traVeEmpty() {
        // Arrange
        cv.setRawText("đã đọc PDF");

        // Act
        Optional<CvUploadTransactions.PdfTask> task = tx.claim(1L);

        // Assert
        assertTrue(task.isEmpty());
        assertEquals(CVStatus.PENDING, cv.getStatus());
    }

    @Test
    void claim_khiHopLe_chuyenParsingVaTaoToken() {
        // Arrange

        // Act
        CvUploadTransactions.PdfTask task = tx.claim(1L).orElseThrow();

        // Assert
        assertEquals(1L, task.id());
        assertEquals("cv.pdf", task.path());
        assertEquals(task.token(), cv.getPdfProcessingToken());
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertNotNull(cv.getPdfProcessingStartedAt());
    }

    @Test
    void claim_lanHaiKhiDangParsing_traVeEmpty() {
        // Arrange
        tx.claim(1L);

        // Act
        Optional<CvUploadTransactions.PdfTask> second = tx.claim(1L);

        // Assert
        assertTrue(second.isEmpty());
        assertEquals(CVStatus.PARSING, cv.getStatus());
    }

    @Test
    void finishPdf_khiDungToken_duaVePendingVoiVanBan() {
        // Arrange
        CvUploadTransactions.PdfTask task = tx.claim(1L).orElseThrow();

        // Act
        tx.finishPdf(task, "Java Spring Boot");

        // Assert
        assertEquals(CVStatus.PENDING, cv.getStatus());
        assertEquals("Java Spring Boot", cv.getRawText());
        assertNull(cv.getPdfProcessingToken());
        assertNull(cv.getErrorMessage());
        assertTrue(tx.claim(1L).isEmpty());
    }

    @Test
    void finishPdf_khiTokenCu_khongGhiDeTaskMoi() {
        // Arrange
        CvUploadTransactions.PdfTask old = tx.claim(1L).orElseThrow();
        cv.setPdfProcessingStartedAt(LocalDateTime.now().minusMinutes(10));
        tx.recover(1L, LocalDateTime.now().minusMinutes(5));
        CvUploadTransactions.PdfTask current = tx.claim(1L).orElseThrow();

        // Act
        tx.finishPdf(old, "stale text");

        // Assert
        assertNull(cv.getRawText());
        assertEquals(current.token(), cv.getPdfProcessingToken());
    }

    @Test
    void failPdf_khiDungToken_chuyenParsedFailedVaCatMessage() {
        // Arrange
        CvUploadTransactions.PdfTask task = tx.claim(1L).orElseThrow();

        // Act
        tx.failPdf(task, "x".repeat(300));

        // Assert
        assertEquals(CVStatus.PARSED_FAILED, cv.getStatus());
        assertEquals(250, cv.getErrorMessage().length());
        assertNull(cv.getPdfProcessingToken());
        assertEquals("cv.pdf", cv.getFilePath());
    }

    @Test
    void failPdf_khiTokenCu_khongAnhHuongTaskMoi() {
        // Arrange
        CvUploadTransactions.PdfTask old = tx.claim(1L).orElseThrow();
        cv.setPdfProcessingStartedAt(LocalDateTime.now().minusMinutes(10));
        tx.recover(1L, LocalDateTime.now().minusMinutes(5));
        CvUploadTransactions.PdfTask current = tx.claim(1L).orElseThrow();

        // Act
        tx.failPdf(old, "stale failure");

        // Assert
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertNull(cv.getErrorMessage());
        assertEquals(current.token(), cv.getPdfProcessingToken());
    }

    // ------------------------------------------------------------------ recover

    @Test
    void recover_khiTaskQuaHan_duaVePending() {
        // Arrange
        tx.claim(1L);
        cv.setPdfProcessingStartedAt(LocalDateTime.now().minusMinutes(10));

        // Act
        tx.recover(1L, LocalDateTime.now().minusMinutes(5));

        // Assert
        assertEquals(CVStatus.PENDING, cv.getStatus());
        assertNull(cv.getPdfProcessingToken());
        assertNull(cv.getPdfProcessingStartedAt());
    }

    @Test
    void recover_khiTaskConHan_khongThayDoi() {
        // Arrange
        CvUploadTransactions.PdfTask task = tx.claim(1L).orElseThrow();
        cv.setPdfProcessingStartedAt(LocalDateTime.now().minusMinutes(1));

        // Act
        tx.recover(1L, LocalDateTime.now().minusMinutes(5));

        // Assert
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertEquals(task.token(), cv.getPdfProcessingToken());
    }

    // ------------------------------------------------------------------ retry / status

    @Test
    void retry_khiKhongTimThayCv_nemNotFound() {
        // Arrange
        when(cvs.findLocked(2L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.retry(2L, null));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void retry_khiSaiChuSoHuu_nemNotFound() {
        // Arrange
        cv.setJob(ownedJob(2L, JobStatus.OPEN));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.retry(1L, 99L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void retry_khiTrangThaiKhongPhaiFailed_nemConflict() {
        // Arrange
        cv.setJob(ownedJob(2L, JobStatus.OPEN));
        cv.setStatus(CVStatus.PENDING);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.retry(1L, 2L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void retry_khiHopLe_duaVePendingVaXoaLoi() {
        // Arrange
        cv.setJob(ownedJob(2L, JobStatus.OPEN));
        cv.setStatus(CVStatus.PARSED_FAILED);
        cv.setErrorMessage("PDF scan");
        cv.setPdfProcessingToken("token");
        cv.setNlpProcessingToken("nlp-token");
        MatchResult matchResult = new MatchResult();
        matchResult.setAlgorithmVersion("weighted-coverage-v1");
        cv.setMatchResult(matchResult);

        // Act
        CvStatusResponse response = tx.retry(1L, 2L);

        // Assert
        assertEquals(CVStatus.PENDING, response.getStatus());
        assertNull(response.getErrorMessage());
        assertFalse(response.getTextExtracted());
        assertEquals(CVStatus.PENDING, cv.getStatus());
        assertNull(cv.getErrorMessage());
        assertNull(cv.getPdfProcessingToken());
        assertNull(cv.getNlpProcessingToken());
        assertNull(cv.getMatchResult().getAlgorithmVersion());
    }

    // ------------------------------------------------------------------ cleanup tickets

    @Test
    void claimCleanup_khiTicketDaCommit_traVeEmpty() {
        // Arrange
        when(pending.findLocked("committed.pdf")).thenReturn(Optional.empty());

        // Act
        Optional<String> token = tx.claimCleanup("committed.pdf", true);

        // Assert
        assertTrue(token.isEmpty());
    }

    @Test
    void claimCleanup_khiChuaDenHan_traVeEmpty() {
        // Arrange
        when(pending.findLocked("orphan.pdf"))
                .thenReturn(Optional.of(ticket("orphan.pdf", LocalDateTime.now().plusMinutes(1))));

        // Act
        Optional<String> token = tx.claimCleanup("orphan.pdf", false);

        // Assert
        assertTrue(token.isEmpty());
    }

    @Test
    void claimCleanup_khiDuDieuKien_taoTokenVaDayHan() {
        // Arrange
        PendingUploadCleanup orphan = ticket("orphan.pdf", LocalDateTime.now().minusMinutes(1));
        when(pending.findLocked("orphan.pdf")).thenReturn(Optional.of(orphan));

        // Act
        String token = tx.claimCleanup("orphan.pdf", false).orElseThrow();

        // Assert
        assertEquals(token, orphan.getCleanupToken());
        assertTrue(orphan.getEligibleAt().isAfter(LocalDateTime.now().plusMinutes(9)));
    }

    @Test
    void claimCleanup_khiImmediate_boQuaHanCho() {
        // Arrange
        PendingUploadCleanup orphan = ticket("orphan.pdf", LocalDateTime.now().plusMinutes(1));
        when(pending.findLocked("orphan.pdf")).thenReturn(Optional.of(orphan));

        // Act
        Optional<String> token = tx.claimCleanup("orphan.pdf", true);

        // Assert
        assertTrue(token.isPresent());
    }

    @Test
    void finishCleanup_khiThanhCong_xoaTicket() {
        // Arrange
        PendingUploadCleanup orphan = ticket("orphan.pdf", LocalDateTime.now().minusMinutes(1));
        when(pending.findLocked("orphan.pdf")).thenReturn(Optional.of(orphan));
        String token = tx.claimCleanup("orphan.pdf", false).orElseThrow();

        // Act
        tx.finishCleanup("orphan.pdf", token, true);

        // Assert
        verify(pending).delete(orphan);
    }

    @Test
    void finishCleanup_khiThatBai_dayHan30Giay() {
        // Arrange
        PendingUploadCleanup orphan = ticket("orphan.pdf", LocalDateTime.now().minusMinutes(1));
        when(pending.findLocked("orphan.pdf")).thenReturn(Optional.of(orphan));
        String token = tx.claimCleanup("orphan.pdf", false).orElseThrow();

        // Act
        tx.finishCleanup("orphan.pdf", token, false);

        // Assert
        verify(pending, never()).delete(any());
        assertTrue(orphan.getEligibleAt().isAfter(LocalDateTime.now().plusSeconds(20)));
    }

    @Test
    void finishCleanup_khiTokenCu_khongXoaTicket() {
        // Arrange
        PendingUploadCleanup orphan = ticket("orphan.pdf", LocalDateTime.now().minusMinutes(1));
        when(pending.findLocked("orphan.pdf")).thenReturn(Optional.of(orphan));
        String first = tx.claimCleanup("orphan.pdf", false).orElseThrow();
        String next = tx.claimCleanup("orphan.pdf", true).orElseThrow();

        // Act
        tx.finishCleanup("orphan.pdf", first, true);

        // Assert
        verify(pending, never()).delete(any());
        assertEquals(next, orphan.getCleanupToken());
    }
}
