package ATS.service;

import ATS.dto.CvExtractionDetail;
import ATS.dto.CvQueueResponse;
import ATS.entities.CVSkills;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.entities.Skills;
import ATS.enums.CVStatus;
import ATS.enums.MatchMethod;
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

    // ------------------------------------------------------------------ list: validation

    @Test
    void list_khiPageAm_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.list(10L, 1L, null, -1, 10));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void list_khiSizeBangKhong_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.list(10L, 1L, null, 0, 0));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void list_khiSizeLonHon100_nemBadRequest() {
        // Arrange

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.list(10L, 1L, null, 0, 101));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(cvs, jobs);
    }

    @Test
    void list_khiKhongTimThayJob_nemNotFound() {
        // Arrange
        when(jobs.findById(10L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.list(10L, null, null, 0, 10));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verifyNoInteractions(cvs);
    }

    // ------------------------------------------------------------------ list: scope and aggregation

    @Test
    void list_khiUserIdNull_truyVanTheoJobVaTraVeDuLieu() {
        // Arrange
        when(jobs.findById(10L)).thenReturn(Optional.of(job));
        when(cvs.findQueueByJob(eq(10L), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(cv)));
        CVRepository.StatusCount count = mock(CVRepository.StatusCount.class);
        when(count.getStatus()).thenReturn(CVStatus.PARSED);
        when(count.getTotal()).thenReturn(3L);
        when(cvs.countQueueByJob(10L)).thenReturn(List.of(count));

        // Act
        CvQueueResponse res = service.list(10L, null, null, 0, 10);

        // Assert
        assertAll(
                () -> assertEquals(1, res.items().size()),
                () -> assertEquals("CV-5.pdf", res.items().get(0).filename()),
                () -> assertEquals(3L, res.statusCounts().get("PARSED")),
                () -> assertEquals(0L, res.statusCounts().get("PENDING")),
                () -> assertEquals(CVStatus.values().length, res.statusCounts().size()));
        verify(cvs).countQueueByJob(10L);
        verify(cvs, never()).countQueue(anyLong(), anyLong());
    }

    @Test
    void list_khiUserIdKhacNull_truyVanTheoChuSoHuu() {
        // Arrange
        when(jobs.findByJobIdAndUserId(10L, 1L)).thenReturn(Optional.of(job));
        when(cvs.findQueue(eq(10L), eq(1L), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(cv)));
        when(cvs.countQueue(10L, 1L)).thenReturn(List.of());

        // Act
        CvQueueResponse res = service.list(10L, 1L, null, 0, 10);

        // Assert
        assertEquals(1, res.items().size());
        assertEquals(10L, res.items().get(0).jobId());
        verify(jobs).findByJobIdAndUserId(10L, 1L);
        verify(cvs).findQueue(eq(10L), eq(1L), isNull(), any(PageRequest.class));
        verify(cvs, never()).findQueueByJob(anyLong(), any(), any());
    }

    @Test
    void list_khiCvCoTenFileGoc_traVeTenFileGoc() {
        // Arrange
        cv.setOriginalFilename("NguyenVanAn.pdf");
        when(jobs.findById(10L)).thenReturn(Optional.of(job));
        when(cvs.findQueueByJob(eq(10L), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(cv)));
        when(cvs.countQueueByJob(10L)).thenReturn(List.of());

        // Act
        CvQueueResponse res = service.list(10L, null, null, 0, 10);

        // Assert
        assertEquals("NguyenVanAn.pdf", res.items().get(0).filename());
    }

    // ------------------------------------------------------------------ detail

    @Test
    void detail_khiUserIdNull_anhXaDayDuDuLieuDaDoc() {
        // Arrange
        cv.setOriginalFilename("NguyenVanAn.pdf");
        cv.setPhone("0901234567");
        Skills skill = new Skills();
        skill.setSkillId(7L);
        skill.setCanonicalName("Java");
        CVSkills cvSkill = new CVSkills();
        cvSkill.setSkill(skill);
        cvSkill.setMatchMethod(MatchMethod.EXACT);
        cv.getCvSkills().add(cvSkill);
        when(cvs.findById(5L)).thenReturn(Optional.of(cv));

        // Act
        CvExtractionDetail detail = service.detail(5L, null);

        // Assert
        assertAll(
                () -> assertEquals("NguyenVanAn.pdf", detail.cv().filename()),
                () -> assertTrue(detail.cv().textExtracted()),
                () -> assertEquals("0901234567", detail.phone()),
                () -> assertEquals(1, detail.skills().size()),
                () -> assertEquals(7L, detail.skills().get(0).skillId()),
                () -> assertEquals("Java", detail.skills().get(0).canonicalName()),
                () -> assertEquals(MatchMethod.EXACT, detail.skills().get(0).matchMethod()),
                () -> assertTrue(detail.experiences().isEmpty()),
                () -> assertTrue(detail.educations().isEmpty()));
        verify(cvs, never()).findOwned(anyLong(), anyLong());
    }

    @Test
    void detail_khiUserIdKhacNull_dungTruyVanTheoChuSoHuu() {
        // Arrange
        cv.setOriginalFilename("NguyenVanAn.pdf");
        when(cvs.findOwned(5L, 1L)).thenReturn(Optional.of(cv));

        // Act
        CvExtractionDetail detail = service.detail(5L, 1L);

        // Assert
        assertEquals("NguyenVanAn.pdf", detail.cv().filename());
        verify(cvs).findOwned(5L, 1L);
        verify(cvs, never()).findById(anyLong());
    }

    @Test
    void detail_khiKhongSoHuu_nemNotFound() {
        // Arrange
        when(cvs.findOwned(5L, 99L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.detail(5L, 99L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    // ------------------------------------------------------------------ file

    @Test
    void file_khiUserIdNull_traVeDuongDanVaTenFile() {
        // Arrange
        cv.setOriginalFilename("NguyenVanAn.pdf");
        when(cvs.findById(5L)).thenReturn(Optional.of(cv));

        // Act
        CvQueryService.StoredFile stored = service.file(5L, null);

        // Assert
        assertEquals("users/1/jobs/10/file.pdf", stored.path());
        assertEquals("NguyenVanAn.pdf", stored.filename());
    }

    @Test
    void file_khiKhongCoTenFile_dungTenMacDinhTheoCvId() {
        // Arrange
        cv.setOriginalFilename(null);
        when(cvs.findById(5L)).thenReturn(Optional.of(cv));

        // Act
        CvQueryService.StoredFile stored = service.file(5L, null);

        // Assert
        assertEquals("CV-5.pdf", stored.filename());
    }

    @Test
    void file_khiKhongTimThay_nemNotFound() {
        // Arrange
        when(cvs.findOwned(5L, 99L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.file(5L, 99L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}
