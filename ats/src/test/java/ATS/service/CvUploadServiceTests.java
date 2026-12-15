package ATS.service;

import ATS.dto.CvUploadResult;
import ATS.entities.Job;
import ATS.enums.CVStatus;
import ATS.enums.JobStatus;
import ATS.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CvUploadServiceTests {
    private FileStorageService storage;
    private JobRepository jobs;
    private CvUploadTransactions transactions;
    private UploadCleanupWorker cleanup;
    private CvPdfWorker worker;
    private CvUploadService service;
    private Job job;

    @BeforeEach
    void setUp() {
        storage = mock(FileStorageService.class);
        transactions = mock(CvUploadTransactions.class);
        cleanup = mock(UploadCleanupWorker.class);
        worker = mock(CvPdfWorker.class);
        jobs = mock(JobRepository.class);
        job = new Job();
        job.setJobId(10L);
        job.setStatus(JobStatus.OPEN);
        when(jobs.findByJobIdAndUserId(10L, 1L)).thenReturn(Optional.of(job));
        when(jobs.findById(10L)).thenReturn(Optional.of(job));
        service = new CvUploadService(storage, jobs, transactions, cleanup, worker);
    }

    private MockMultipartFile file(String name) {
        return new MockMultipartFile("files", name, "application/pdf", new byte[]{1, 2});
    }

    private CvUploadResult failure(String filename, String message) {
        return CvUploadResult.builder().filename(filename).success(false).errorMessage(message).build();
    }

    // ------------------------------------------------------------------ uploadCvs: job guards

    @Test
    void uploadCvs_khiKhongTimThayJob_nemNotFound() {
        // Arrange
        when(jobs.findByJobIdAndUserId(99L, 1L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadCvs(99L, List.of(file("cv.pdf")), 1L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiJobDaDong_nemConflict() {
        // Arrange
        job.setStatus(JobStatus.CLOSED);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadCvs(10L, List.of(file("cv.pdf")), 1L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiDanhSachFileNull_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadCvs(10L, null, 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiDanhSachFileRong_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.uploadCvs(10L, List.of(), 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    // ------------------------------------------------------------------ uploadSingle: happy path

    @Test
    void uploadCvs_khiHopLe_commitTruocKhiGiaoTaskVaChiSubmitId() {
        // Arrange
        var file = file("cv.pdf");
        when(storage.newFilePath(1L, 10L)).thenReturn("path.pdf");
        when(transactions.register(10L, 1L, "path.pdf", "cv.pdf")).thenReturn(
                CvUploadResult.builder().cvId(20L).status(CVStatus.PENDING).success(true).build());

        // Act
        CvUploadResult result = service.uploadCvs(10L, List.of(file), 1L).get(0);

        // Assert
        assertAll(
                () -> assertTrue(result.getSuccess()),
                () -> assertEquals(20L, result.getCvId()),
                () -> assertEquals(CVStatus.PENDING, result.getStatus()),
                () -> assertNull(result.getEmail()));
        var order = inOrder(transactions, storage, worker);
        order.verify(transactions).reserve("path.pdf");
        order.verify(storage).uploadFile(file, "path.pdf");
        order.verify(transactions).register(10L, 1L, "path.pdf", "cv.pdf");
        order.verify(worker).submit(20L);
        verifyNoInteractions(cleanup);
    }

    @Test
    void uploadCvs_khiUserIdNull_timJobTheoId() {
        // Arrange
        ATS.entities.User owner = new ATS.entities.User();
        owner.setId(1L);
        job.setUser(owner);
        when(storage.newFilePath(1L, 10L)).thenReturn("path.pdf");
        when(transactions.register(10L, null, "path.pdf", "cv.pdf")).thenReturn(
                CvUploadResult.builder().cvId(20L).success(true).build());

        // Act
        CvUploadResult result = service.uploadCvs(10L, List.of(file("cv.pdf")), null).get(0);

        // Assert
        assertTrue(result.getSuccess());
        verify(jobs).findById(10L);
        verify(jobs, never()).findByJobIdAndUserId(any(), any());
    }

    // ------------------------------------------------------------------ uploadSingle: failure compensation

    @Test
    void uploadCvs_khiDatabaseFailure_chiDonFileLoiVaTiepTucBatch() {
        // Arrange
        when(storage.newFilePath(1L, 10L)).thenReturn("first.pdf", "second.pdf", "third.pdf");
        when(transactions.register(10L, 1L, "first.pdf", "a.pdf")).thenReturn(
                CvUploadResult.builder().cvId(1L).success(true).build());
        when(transactions.register(10L, 1L, "second.pdf", "b.pdf"))
                .thenThrow(new IllegalStateException("commit failed"));
        when(transactions.register(10L, 1L, "third.pdf", "c.pdf")).thenReturn(
                CvUploadResult.builder().cvId(3L).success(true).build());

        // Act
        List<CvUploadResult> result =
                service.uploadCvs(10L, List.of(file("a.pdf"), file("b.pdf"), file("c.pdf")), 1L);

        // Assert
        assertEquals(List.of(true, false, true),
                result.stream().map(CvUploadResult::getSuccess).toList());
        verify(cleanup).delete("second.pdf", true);
        verify(cleanup, never()).delete("first.pdf", true);
        verify(cleanup, never()).delete("third.pdf", true);
        verify(worker).submit(1L);
        verify(worker).submit(3L);
        verifyNoMoreInteractions(worker);
    }

    @Test
    void uploadCvs_khiDatabaseFailure_traVeKetQuaThatBaiCoThongDiep() {
        // Arrange
        when(storage.newFilePath(1L, 10L)).thenReturn("failed.pdf");
        when(transactions.register(10L, 1L, "failed.pdf", "cv.pdf"))
                .thenThrow(new IllegalStateException("commit failed"));

        // Act
        CvUploadResult result = service.uploadCvs(10L, List.of(file("cv.pdf")), 1L).get(0);

        // Assert
        assertAll(
                () -> assertFalse(result.getSuccess()),
                () -> assertEquals("cv.pdf", result.getFilename()),
                () -> assertTrue(result.getErrorMessage().contains("Không lưu được hồ sơ")));
        verify(worker, never()).submit(any());
    }

    @Test
    void uploadCvs_khiStorageFailure_dungTicketDaDangKyDeDon() {
        // Arrange
        when(storage.newFilePath(1L, 10L)).thenReturn("failed.pdf");
        doThrow(new IllegalStateException("network")).when(storage).uploadFile(any(), eq("failed.pdf"));

        // Act
        CvUploadResult result = service.uploadCvs(10L, List.of(file("cv.pdf")), 1L).get(0);

        // Assert
        assertFalse(result.getSuccess());
        verify(transactions).reserve("failed.pdf");
        verify(transactions, never()).register(any(), any(), any(), any());
        verify(cleanup).delete("failed.pdf", true);
        verifyNoInteractions(worker);
    }

    // ------------------------------------------------------------------ uploadSingle: file validation

    @Test
    void uploadCvs_khiDuoiFileKhongPhaiPdf_khongChamStorage() {
        // Arrange

        // Act
        List<CvUploadResult> result = service.uploadCvs(10L, List.of(file("cv.docx")), 1L);

        // Assert
        assertTrue(result.stream().noneMatch(CvUploadResult::getSuccess));
        assertEquals("Cần file PDF có nội dung và tên hợp lệ", result.get(0).getErrorMessage());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiFileRong_khongChamStorage() {
        // Arrange
        var empty = new MockMultipartFile("files", "empty.pdf", "application/pdf", new byte[0]);

        // Act
        List<CvUploadResult> result = service.uploadCvs(10L, List.of(empty), 1L);

        // Assert
        assertTrue(result.stream().noneMatch(CvUploadResult::getSuccess));
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiFileNull_trongBatch_traVeThatBaiVaKhongChamStorage() {
        // Arrange

        // Act
        List<CvUploadResult> result =
                service.uploadCvs(10L, java.util.Collections.singletonList((org.springframework.web.multipart.MultipartFile) null), 1L);

        // Assert
        assertFalse(result.get(0).getSuccess());
        assertNull(result.get(0).getFilename());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiTenFileDaiHon255KyTu_khongChamStorage() {
        // Arrange
        String longName = "a".repeat(252) + ".pdf";

        // Act
        List<CvUploadResult> result = service.uploadCvs(10L, List.of(file(longName)), 1L);

        // Assert
        assertFalse(result.get(0).getSuccess());
        verifyNoInteractions(storage, transactions, cleanup, worker);
    }

    @Test
    void uploadCvs_khiDuoiPdfVietHoa_vanChapNhan() {
        // Arrange
        when(storage.newFilePath(1L, 10L)).thenReturn("path.pdf");
        when(transactions.register(10L, 1L, "path.pdf", "CV.PDF")).thenReturn(
                CvUploadResult.builder().cvId(20L).success(true).build());

        // Act
        List<CvUploadResult> result = service.uploadCvs(10L, List.of(file("CV.PDF")), 1L);

        // Assert
        assertTrue(result.get(0).getSuccess());
        verify(worker).submit(20L);
    }
}
