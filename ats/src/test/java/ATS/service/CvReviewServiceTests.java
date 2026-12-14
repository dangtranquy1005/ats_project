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

    @Test
    void saveUpdatesReviewIncrementsVersionAndSupportsCrossOwnerScope() {
        when(cvs.findJobIdByCvId(20L)).thenReturn(Optional.of(10L));
        when(jobs.findForUpdate(10L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));

        CvReviewResponse saved = service.save(20L, null, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Ứng viên tốt", 0L));
        assertEquals(HrReviewStatus.SHORTLISTED, saved.reviewStatus());
        assertEquals("Ứng viên tốt", saved.note());
        assertEquals(1L, saved.version());
        assertNotNull(saved.reviewedAt());

        // Idempotent save with identical status & note does not bump version
        CvReviewResponse same = service.save(20L, null, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "Ứng viên tốt", 1L));
        assertEquals(1L, same.version());
    }

    @Test
    void saveRejectsStaleVersionClosedJobUnreadyCvAndInvalidInput() {
        when(cvs.findOwnedJobId(20L, 1L)).thenReturn(Optional.of(10L));
        when(jobs.findOwnedForUpdate(10L, 1L)).thenReturn(Optional.of(job));
        when(cvs.findLocked(20L)).thenReturn(Optional.of(cv));

        // Validation errors (400)
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(null, "note", 0L))).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "x".repeat(5001), 0L))).getStatusCode());

        // Optimistic locking conflict (409)
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 99L))).getStatusCode());

        // Unready CV cannot be shortlisted/rejected (409)
        cv.setStatus(CVStatus.PARSING);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.REJECTED, "ok", 0L))).getStatusCode());

        // Closed job cannot be edited (409)
        cv.setStatus(CVStatus.PARSED);
        job.setStatus(JobStatus.CLOSED);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.save(20L, 1L, new CvReviewRequest(HrReviewStatus.SHORTLISTED, "ok", 0L))).getStatusCode());
    }
}
