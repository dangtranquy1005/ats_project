package ATS.service;

import ATS.dto.CvExtractionDetail;
import ATS.dto.CvQueueResponse;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.enums.CVStatus;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CvQueryServiceTests {
    private CVRepository cvs;
    private JobRepository jobs;
    private CvQueryService service;
    private Job job;
    private CVs cv;

    @BeforeEach
    void setUp() {
        cvs = mock(CVRepository.class);
        jobs = mock(JobRepository.class);
        service = new CvQueryService(cvs, jobs);
        job = new Job();
        job.setJobId(10L);
        cv = new CVs();
        cv.setCvId(5L);
        cv.setJob(job);
        cv.setFilePath("users/1/jobs/10/file.pdf");
        cv.setStatus(CVStatus.PARSED);
        cv.setRawText("Java Spring Boot");
    }

    @Test
    void listValidatesPaginationAndAggregatesStatusCounts() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.list(10L, 1L, null, -1, 10)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.list(10L, 1L, null, 0, 101)).getStatusCode());

        when(jobs.findById(10L)).thenReturn(Optional.of(job));
        when(cvs.findQueueByJob(eq(10L), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(cv)));
        var count = mock(CVRepository.StatusCount.class);
        when(count.getStatus()).thenReturn(CVStatus.PARSED);
        when(count.getTotal()).thenReturn(3L);
        when(cvs.countQueueByJob(10L)).thenReturn(List.of(count));

        CvQueueResponse res = service.list(10L, null, null, 0, 10);
        assertEquals(1, res.items().size());
        assertEquals("CV-5.pdf", res.items().get(0).filename());
        assertEquals(3L, res.statusCounts().get("PARSED"));
        assertEquals(0L, res.statusCounts().get("PENDING"));
    }

    @Test
    void detailAndFileSupportOwnedAndOrgWideScope() {
        cv.setOriginalFilename("NguyenVanAn.pdf");
        when(cvs.findOwned(5L, 1L)).thenReturn(Optional.of(cv));
        when(cvs.findById(5L)).thenReturn(Optional.of(cv));

        CvExtractionDetail owned = service.detail(5L, 1L);
        assertEquals("NguyenVanAn.pdf", owned.cv().filename());
        assertTrue(owned.cv().textExtracted());

        CvQueryService.StoredFile stored = service.file(5L, null);
        assertEquals("users/1/jobs/10/file.pdf", stored.path());
        assertEquals("NguyenVanAn.pdf", stored.filename());

        when(cvs.findOwned(5L, 99L)).thenReturn(Optional.empty());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> service.detail(5L, 99L)).getStatusCode());
    }
}
