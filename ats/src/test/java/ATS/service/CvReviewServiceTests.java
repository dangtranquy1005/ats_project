package ATS.service;

import ATS.dto.CvReviewRequest;
import ATS.dto.CvReviewResponse;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.enums.CVStatus;
import ATS.enums.HrReviewStatus;
import ATS.enums.JobStatus;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CvReviewServiceTests {
    private CVRepository cvs;
    private JobRepository jobs;
    private CvReviewService service;
    private Job job;
    private CVs cv;

    @BeforeEach
    void setUp() {
        cvs = mock(CVRepository.class);
        jobs = mock(JobRepository.class);
        service = new CvReviewService(cvs, jobs);
        job = new Job();
        job.setJobId(10L);
        job.setStatus(JobStatus.OPEN);
        cv = new CVs();
        cv.setCvId(20L);
        cv.setJob(job);
        cv.setStatus(CVStatus.SCORED);
        cv.setHrReviewStatus(HrReviewStatus.PENDING);
        cv.setHrNote("");
        cv.setHrReviewVersion(0L);
    }

    private void stubOwnedReviewPath() {
        when(cvs.findOwnedJobId(20L, 1L)).thenReturn(Optional.of(10L));
        when(jobs.findOwnedForUpdate(10L, 1L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));
    }

    // ------------------------------------------------------------------ save: happy path

    @Test
    void save_khiHopLe_capNhatReviewVaTangVersion() {
        // Arrange
        when(cvs.findJobIdByCvId(20L)).thenReturn(Optional.of(10L));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));

        // Act
        CvReviewResponse saved = service.save(20L, null,
                new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Ứng viên tốt", 0L));

        // Assert
        assertAll(
                () -> assertEquals(HrReviewStatus.SHORTLISTED, saved.reviewStatus()),
                () -> assertEquals("Ứng viên tốt", saved.note()),
                () -> assertEquals(1L, saved.version()),
                () -> assertNotNull(saved.reviewedAt()),
                () -> assertTrue(saved.canReview()),
                () -> assertTrue(saved.canEdit()));
        verify(cvs).findJobIdByCvId(20L);
        verify(jobs).findForUpdate(10L);
        verify(cvs).findLocked(20L);
    }

    @Test
    void save_khiTrangThaiVaGhiChuKhongDoi_khongTangVersion() {
        // Arrange
        when(cvs.findJobIdByCvId(20L)).thenReturn(Optional.of(10L));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));
        service.save(20L, null, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Ứng viên tốt", 0L));

        // Act
        CvReviewResponse same = service.save(20L, null,
                new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Ứng viên tốt", 1L));

        // Assert
        assertEquals(1L, same.version());
        assertEquals(HrReviewStatus.SHORTLISTED, cv.getHrReviewStatus());
    }

    @Test
    void save_khiUserIdKhacNull_dungTruyVanTheoChuSoHuu() {
        // Arrange
        stubOwnedReviewPath();

        // Act
        CvReviewResponse saved = service.save(20L, 1L,
                new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 0L));

        // Assert
        assertEquals(1L, saved.version());
        verify(cvs).findOwnedJobId(20L, 1L);
        verify(jobs).findOwnedForUpdate(10L, 1L);
    }

    @Test
    void save_khiChuyenVePending_xoaReviewedAt() {
        // Arrange
        cv.setHrReviewStatus(HrReviewStatus.SHORTLISTED);
        cv.setHrReviewedAt(java.time.LocalDateTime.now());
        when(cvs.findJobIdByCvId(20L)).thenReturn(Optional.of(10L));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));

        // Act
        CvReviewResponse saved = service.save(20L, null,
                new CvReviewRequest(HrReviewStatus.PENDING, "chờ đánh giá", 0L));

        // Assert
        assertNull(saved.reviewedAt());
        assertEquals(HrReviewStatus.PENDING, saved.reviewStatus());
    }

    // ------------------------------------------------------------------ save: validation (400)

    @Test
    void save_khiReviewStatusNull_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(null, "note", 0L)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void save_khiNoteNull_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, null, 0L)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void save_khiNoteDaiHon5000KyTu_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L,
                        new CvReviewRequest(HrReviewStatus.SHORTLISTED, "x".repeat(5001), 0L)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void save_khiExpectedVersionNull_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", null)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void save_khiExpectedVersionAm_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", -1L)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    // ------------------------------------------------------------------ save: state conflicts (409) and not found

    @Test
    void save_khiExpectedVersionCu_nemConflict() {
        // Arrange
        stubOwnedReviewPath();

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L,
                        new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 99L)));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(0L, cv.getHrReviewVersion());
    }

    @Test
    void save_khiCvChuaSanSangVaReject_nemConflict() {
        // Arrange
        cv.setStatus(CVStatus.PARSING);
        stubOwnedReviewPath();

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L,
                        new CvReviewRequest(HrReviewStatus.REJECTED, "ok", 0L)));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(HrReviewStatus.PENDING, cv.getHrReviewStatus());
    }

    @Test
    void save_khiJobDaDong_nemConflict() {
        // Arrange
        cv.setStatus(CVStatus.PARSED);
        job.setStatus(JobStatus.CLOSED);
        stubOwnedReviewPath();

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L,
                        new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 0L)));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(cvs, never()).findLocked(anyLong());
    }

    @Test
    void save_khiKhongTimThayCv_nemNotFound() {
        // Arrange
        when(cvs.findOwnedJobId(20L, 1L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L,
                        new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 0L)));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(jobs);
    }

    // ------------------------------------------------------------------ get

    @Test
    void get_khiTimThay_traVeTrangThaiReview() {
        // Arrange
        cv.setStatus(CVStatus.PARSED);
        when(cvs.findOwned(20L, 1L)).thenReturn(Optional.of(cv));

        // Act
        CvReviewResponse response = service.get(20L, 1L);

        // Assert
        assertAll(
                () -> assertEquals(20L, response.cvId()),
                () -> assertEquals(10L, response.jobId()),
                () -> assertEquals(HrReviewStatus.PENDING, response.reviewStatus()),
                () -> assertEquals(0L, response.version()),
                () -> assertTrue(response.canReview()),
                () -> assertTrue(response.canEdit()));
    }

    @Test
    void get_khiKhongTimThay_nemNotFound() {
        // Arrange
        when(cvs.findOwned(20L, 99L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.get(20L, 99L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}
