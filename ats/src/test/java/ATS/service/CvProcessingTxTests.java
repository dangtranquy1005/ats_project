package ATS.service;

import ATS.dto.*;
import ATS.entities.*;
import ATS.enums.*;
import ATS.repository.*;
import ATS.service.impl.CvProcessingTxImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CvProcessingTxTests {

    private final CVRepository cvs = mock(CVRepository.class);
    private final SkillRepository skills = mock(SkillRepository.class);
    private final NlpSkillDictionary dictionary = mock(NlpSkillDictionary.class);
    private final CvProcessingTxImpl tx = new CvProcessingTxImpl(cvs, skills, dictionary,
            new NlpResultMapper(), JsonMapper.builder().build());
    private final CVs cv = new CVs();

    @BeforeEach
    void setUp() {
        cv.setCvId(10L);
        cv.setRawText("Skills: Java");
        when(cvs.findLocked(10L)).thenReturn(Optional.of(cv));
        when(cvs.findById(10L)).thenReturn(Optional.of(cv));
    }

    private String claimToken() {
        return tx.claimRequest(10L).orElseThrow().getProcessingToken();
    }

    private AnalyzeResponse response(String token) {
        return AnalyzeResponse.builder().cvId(10L).processingToken(token)
                .skills(List.of()).experiences(List.of()).educations(List.of()).build();
    }

    private Skills javaSkill() {
        Skills skill = new Skills();
        skill.setSkillId(1L);
        return skill;
    }

    // ------------------------------------------------------------------ claim

    @Test
    void claim_khiRawTextNull_traVeFalse() {
        // Arrange
        cv.setRawText(null);

        // Act
        boolean claimed = tx.claim(10L);

        // Assert
        assertFalse(claimed);
        assertEquals(CVStatus.PENDING, cv.getStatus());
    }

    @Test
    void claim_khiKhongTimThayCv_traVeFalse() {
        // Arrange
        when(cvs.findLocked(99L)).thenReturn(Optional.empty());

        // Act
        boolean claimed = tx.claim(99L);

        // Assert
        assertFalse(claimed);
        verify(cvs, never()).flush();
    }

    @Test
    void claimRequest_khiRawTextChiCoKhoangTrang_traVeEmpty() {
        // Arrange
        cv.setRawText("   ");

        // Act
        Optional<AnalyzeRequest> request = tx.claimRequest(10L);

        // Assert
        assertTrue(request.isEmpty());
        assertNull(cv.getNlpProcessingToken());
    }

    @Test
    void claimRequest_khiPdfDangXuLy_traVeEmpty() {
        // Arrange
        cv.setPdfProcessingToken("pdf-task");

        // Act
        Optional<AnalyzeRequest> request = tx.claimRequest(10L);

        // Assert
        assertTrue(request.isEmpty());
        assertEquals(CVStatus.PENDING, cv.getStatus());
    }

    @Test
    void claimRequest_khiHopLe_taoTokenVaChuyenSangParsing() {
        // Arrange
        when(dictionary.snapshot()).thenReturn(List.of());

        // Act
        AnalyzeRequest request = tx.claimRequest(10L).orElseThrow();

        // Assert
        assertNotNull(request.getProcessingToken());
        assertEquals(cv.getNlpProcessingToken(), request.getProcessingToken());
        assertEquals(10L, request.getCvId());
        assertEquals("Skills: Java", request.getRawText());
        assertEquals("pdf", request.getFileType());
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertNull(cv.getErrorMessage());
    }

    @Test
    void claim_lanHaiKhiDangParsing_traVeFalse() {
        // Arrange
        tx.claim(10L);

        // Act
        boolean claimedAgain = tx.claim(10L);

        // Assert
        assertFalse(claimedAgain);
    }

    @Test
    void claimPendingRequest_khiCvDaParsed_traVeEmpty() {
        // Arrange
        cv.setStatus(CVStatus.PARSED);

        // Act
        Optional<AnalyzeRequest> request = tx.claimPendingRequest(10L);

        // Assert
        assertTrue(request.isEmpty());
        assertEquals(CVStatus.PARSED, cv.getStatus());
    }

    @Test
    void claimRequest_khiCvDaParsed_choPhepPhanTichLai() {
        // Arrange
        cv.setStatus(CVStatus.PARSED);

        // Act
        Optional<AnalyzeRequest> request = tx.claimRequest(10L);

        // Assert
        assertTrue(request.isPresent());
        assertEquals(CVStatus.PARSING, cv.getStatus());
    }

    @Test
    void prepareRequest_khiChuaClaim_nemConflict() {
        // Arrange
        cv.setStatus(CVStatus.PENDING);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.prepareRequest(10L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void prepareRequest_khiDangParsing_traVeRequestDayDu() {
        // Arrange
        when(dictionary.snapshot()).thenReturn(List.of());
        String token = claimToken();

        // Act
        AnalyzeRequest request = tx.prepareRequest(10L);

        // Assert
        assertEquals(token, request.getProcessingToken());
        assertEquals("Skills: Java", request.getRawText());
        assertEquals("auto", request.getLanguageHint());
    }

    // ------------------------------------------------------------------ saveResult

    @Test
    void saveResult_khiTrungSkillId_gopMotBanGhiVaUuTienExact() {
        // Arrange
        String token = claimToken();
        Skills java = javaSkill();
        when(skills.findAllById(any())).thenReturn(List.of(java));
        AnalyzeResponse response = response(token);
        response.setSkills(List.of(
                new AnalyzeResponse.Skill(1L, null, "Java", "Java", null, MatchMethod.ALIAS, 1.0, 0, 4),
                new AnalyzeResponse.Skill(1L, null, "Java", "Java", null, MatchMethod.EXACT, 1.0, 0, 4)));

        // Act
        tx.saveResult(10L, response);

        // Assert
        assertEquals(1, cv.getCvSkills().size());
        assertEquals(MatchMethod.EXACT, cv.getCvSkills().get(0).getMatchMethod());
        assertSame(java, cv.getCvSkills().get(0).getSkill());
    }

    @Test
    void saveResult_khiResponseThieuEmail_giuLienHeDaLuu() {
        // Arrange
        cv.setEmail("known@example.com");
        String token = claimToken();

        // Act
        tx.saveResult(10L, response(token));

        // Assert
        assertEquals("known@example.com", cv.getEmail());
    }

    @Test
    void saveResult_khiThanhCong_chuyenParsedVaXoaToken() {
        // Arrange
        String token = claimToken();

        // Act
        tx.saveResult(10L, response(token));

        // Assert
        assertEquals(CVStatus.PARSED, cv.getStatus());
        assertNull(cv.getNlpProcessingToken());
        assertNull(cv.getNlpProcessingStartedAt());
        assertNull(cv.getErrorMessage());
        verify(cvs).flush();
        verify(cvs).saveAndFlush(cv);
    }

    @Test
    void saveResult_khiResponseBiDungLai_nemConflict() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        tx.saveResult(10L, response);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void saveResult_khiCvIdSai_nemConflict() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        response.setCvId(11L);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(CVStatus.PARSING, cv.getStatus());
    }

    @Test
    void saveResult_khiDanhSachNull_nemConflict() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        response.setSkills(null);

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void saveResult_khiMatchMethodFuzzy_nemConflict() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        response.setSkills(List.of(new AnalyzeResponse.Skill(1L, null, "Java", "Java", null,
                MatchMethod.FUZZY, 1.0, 0, 4)));

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(cvs, never()).flush();
    }

    @Test
    void saveResult_khiSkillIdKhongConTrongTuDien_nemConflictVaGiuDuLieuCu() {
        // Arrange
        String token = claimToken();
        CVSkills original = new CVSkills();
        cv.getCvSkills().add(original);
        AnalyzeResponse response = response(token);
        response.setSkills(List.of(new AnalyzeResponse.Skill(99L, null, "Java", "Java", null,
                MatchMethod.EXACT, 1.0, 0, 4)));
        when(skills.findAllById(any())).thenReturn(List.of());

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertSame(original, cv.getCvSkills().get(0));
        verify(cvs, never()).flush();
    }

    @Test
    void saveResult_khiRawNlpResultKhongPhaiJsonObject_nemConflict() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        response.setRawNlpResult("[1,2]");

        // Act
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tx.saveResult(10L, response));

        // Assert
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(CVStatus.PARSING, cv.getStatus());
    }

    @Test
    void saveResult_khiRawNlpResultTrong_tuSinhJsonKhongChuaToken() {
        // Arrange
        String token = claimToken();
        AnalyzeResponse response = response(token);
        response.setRawNlpResult("   ");

        // Act
        tx.saveResult(10L, response);

        // Assert
        assertTrue(cv.getRawNlpResult().contains("cvId"));
        assertFalse(cv.getRawNlpResult().contains("processingToken"));
    }

    // ------------------------------------------------------------------ markFailed

    @Test
    void markFailed_khiDungToken_chuyenParsedFailedVaXoaToken() {
        // Arrange
        String token = claimToken();

        // Act
        tx.markFailed(10L, token, "timeout");

        // Assert
        assertEquals(CVStatus.PARSED_FAILED, cv.getStatus());
        assertEquals("timeout", cv.getErrorMessage());
        assertNull(cv.getNlpProcessingToken());
    }

    @Test
    void markFailed_khiSaiToken_giuNguyenTrangThai() {
        // Arrange
        String token = claimToken();

        // Act
        tx.markFailed(10L, "token-khac", "timeout");

        // Assert
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertNull(cv.getErrorMessage());
        assertEquals(token, cv.getNlpProcessingToken());
    }

    @Test
    void markFailed_khiLyDoDai_catCon250KyTu() {
        // Arrange
        String token = claimToken();
        String reason = "x".repeat(400);

        // Act
        tx.markFailed(10L, token, reason);

        // Assert
        assertEquals(250, cv.getErrorMessage().length());
    }

    @Test
    void markFailed_khiLyDoNull_dungThongDiepMacDinh() {
        // Arrange
        String token = claimToken();

        // Act
        tx.markFailed(10L, token, null);

        // Assert
        assertEquals("Phân tích NLP thất bại", cv.getErrorMessage());
    }

    // ------------------------------------------------------------------ reset / pending

    @Test
    void resetStaleProcessing_khiTaskQuaHan_duaVePending() {
        // Arrange
        claimToken();
        cv.setNlpProcessingStartedAt(LocalDateTime.now().minusMinutes(10));
        when(cvs.findStaleNlpIds(any())).thenReturn(List.of(10L));

        // Act
        int reset = tx.resetStaleProcessing(Instant.now().minusSeconds(300));

        // Assert
        assertEquals(1, reset);
        assertEquals(CVStatus.PENDING, cv.getStatus());
        assertNull(cv.getNlpProcessingToken());
    }

    @Test
    void resetStaleProcessing_khiTaskConHan_khongReset() {
        // Arrange
        claimToken();
        cv.setNlpProcessingStartedAt(LocalDateTime.now());
        when(cvs.findStaleNlpIds(any())).thenReturn(List.of(10L));

        // Act
        int reset = tx.resetStaleProcessing(Instant.now().minusSeconds(300));

        // Assert
        assertEquals(0, reset);
        assertEquals(CVStatus.PARSING, cv.getStatus());
        assertNotNull(cv.getNlpProcessingToken());
    }

    @Test
    void resetStaleProcessing_khiKhongCoTask_traVeKhong() {
        // Arrange
        when(cvs.findStaleNlpIds(any())).thenReturn(List.of());

        // Act
        int reset = tx.resetStaleProcessing(Instant.now());

        // Assert
        assertEquals(0, reset);
        verify(cvs, never()).findLocked(any());
    }

    @Test
    void findStalePendingIds_khiNhanInstant_traVeLocalDateTime() {
        // Arrange
        Instant before = Instant.parse("2026-01-01T00:00:00Z");
        when(cvs.findPendingNlpIds(any())).thenReturn(List.of(3L));

        // Act
        List<Long> ids = tx.findStalePendingIds(before);

        // Assert
        assertEquals(List.of(3L), ids);
        verify(cvs).findPendingNlpIds(LocalDateTime.ofInstant(before, ZoneId.systemDefault()));
    }
}
