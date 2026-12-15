package ATS.service;

import ATS.dto.MatchDetailResponse;
import ATS.dto.PageResponse;
import ATS.dto.RankingFilter;
import ATS.dto.RankingItem;
import ATS.dto.RescoreResult;
import ATS.dto.ScoringConfigRequest;
import ATS.dto.ScoringConfigResponse;
import ATS.dto.ScoringStatusResponse;
import ATS.entities.CVEducation;
import ATS.entities.CVExperience;
import ATS.entities.CVSkills;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.entities.JobRequiredSkill;
import ATS.entities.MatchResult;
import ATS.entities.Skills;
import ATS.enums.CVStatus;
import ATS.enums.JobStatus;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import ATS.repository.MatchResultRepository;
import ATS.service.impl.ScoringServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScoringServiceImplTests {
    private JobRepository jobs;
    private CVRepository cvs;
    private MatchResultRepository results;
    private JobService jobService;
    private ScoringServiceImpl service;
    private Job job;
    private CVs cv;

    @BeforeEach
    void setUp() {
        jobs = mock(JobRepository.class);
        cvs = mock(CVRepository.class);
        results = mock(MatchResultRepository.class);
        jobService = mock(JobService.class);
        service = new ScoringServiceImpl(jobs, cvs, results, jobService, JsonMapper.builder().build());
        job = new Job();
        job.setJobId(1L);
        job.setW1(1);
        cv = new CVs();
        cv.setCvId(10L);
        cv.setCandidateName("Candidate");
        cv.setEmail("candidate@example.com");
        cv.setJob(job);
        cv.setStatus(CVStatus.PARSED);
        when(jobs.findOwnedForUpdate(1L, 2L)).thenReturn(Optional.of(job));
        when(jobs.findByJobIdAndUserId(1L, 2L)).thenReturn(Optional.of(job));
        when(cvs.findAllForScoring(1L)).thenReturn(List.of(cv));
        required(1L, "Java", 3.0, true);
        required(2L, "Spring Boot", 3.0, true);
        required(3L, "Docker", 2.0, false);
    }

    private void required(Long id, String name, Double weight, boolean mandatory) {
        Skills skill = new Skills();
        skill.setSkillId(id);
        skill.setCanonicalName(name);
        JobRequiredSkill required = new JobRequiredSkill();
        required.setJob(job);
        required.setSkill(skill);
        required.setWeight(weight);
        required.setMandatory(mandatory);
        job.getRequiredSkills().add(required);
    }

    private void available(Long... ids) {
        for (Long id : ids) {
            Skills skill = new Skills();
            skill.setSkillId(id);
            CVSkills found = new CVSkills();
            found.setSkill(skill);
            cv.getCvSkills().add(found);
        }
    }

    private CVs scoredCv(Long id, String name) {
        CVs target = new CVs();
        target.setCvId(id);
        target.setCandidateName(name);
        target.setJob(job);
        target.setStatus(CVStatus.SCORED);
        target.setUploadedAt(LocalDateTime.of(2024, 1, 1, 0, 0));
        return target;
    }

    private MatchResult scored(CVs target, double overall, double skill, double cosine) {
        MatchResult result = new MatchResult();
        result.setCv(target);
        result.setOverallScore(overall);
        result.setJaccardScore(skill);
        result.setCosineScore(cosine);
        result.setEducationScore(0.0);
        result.setPassedHardFilter(true);
        result.setAlgorithmVersion(ScoringService.ALGORITHM_VERSION);
        result.setDetailsJson("{}");
        target.setMatchResult(result);
        return result;
    }

    // ---------- Skill coverage ----------

    @Test
    void rescore_CvMatchesAllRequiredSkills_StoresFullCoverageAndMarksScored() {
        // Arrange
        available(1L, 2L, 3L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        MatchResult result = cv.getMatchResult();
        assertEquals(1.0, result.getJaccardScore(), 1e-12);
        assertEquals(1.0, result.getOverallScore(), 1e-12);
        assertTrue(result.isPassedHardFilter());
        assertEquals(CVStatus.SCORED, cv.getStatus());
        verify(results).save(result);
    }

    @Test
    void rescore_CvHasDuplicateAndUnrelatedSkills_CountsEachRequiredSkillOnce() {
        // Arrange
        available(1L, 1L, 2L, 999L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(0.75, cv.getMatchResult().getJaccardScore(), 1e-12);
        assertEquals(0.75, cv.getMatchResult().getOverallScore(), 1e-12);
    }

    @Test
    void rescore_MissingMandatorySkill_FailsHardFilterDespiteHighCoverage() {
        // Arrange
        job.getRequiredSkills().get(0).setWeight(0.01);
        available(2L, 3L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertTrue(cv.getMatchResult().getJaccardScore() > 0.99);
        assertFalse(cv.getMatchResult().isPassedHardFilter());
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));
        assertEquals(List.of("Java"), service.getMatchDetail(10L, 2L).getMissingMandatorySkills());
    }

    @Test
    void getMatchDetail_StandardScoring_ReportsMatchedAndMissingSkills() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));

        // Act
        MatchDetailResponse detail = service.getMatchDetail(10L, 2L);

        // Assert
        assertEquals(List.of("Java", "Spring Boot"), detail.getMatchedSkills());
        assertEquals(List.of("Docker"), detail.getMissingSkills());
        assertEquals(0.75, detail.getSkillScore(), 1e-12);
    }

    // ---------- Re-scoring existing results ----------

    @Test
    void rescore_ExistingResult_UpdatesSameRecordInsteadOfCreatingNewOne() {
        // Arrange
        available(1L, 2L, 3L);
        service.rescore(1L, 2L);
        MatchResult original = cv.getMatchResult();
        original.setMatchResultId(50L);
        original.setCalculatedAt(LocalDateTime.of(2000, 1, 1, 0, 0));
        cv.getCvSkills().clear();

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertSame(original, cv.getMatchResult());
        assertEquals(0.0, original.getJaccardScore());
        assertFalse(original.isPassedHardFilter());
        assertTrue(original.getCalculatedAt().getYear() > 2000);
    }

    @Test
    void rescore_ReviewedCv_KeepsReviewedStatus() {
        // Arrange
        available(1L, 2L, 3L);
        service.rescore(1L, 2L);
        cv.setStatus(CVStatus.REVIEWED);
        cv.getCvSkills().clear();

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(CVStatus.REVIEWED, cv.getStatus());
    }

    // ---------- Job validation ----------

    @Test
    void rescore_JobWithoutRequiredSkills_ThrowsBadRequestWithoutSaving() {
        // Arrange
        job.getRequiredSkills().clear();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(results, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, 0.0, -1.0, Double.POSITIVE_INFINITY})
    void rescore_InvalidSkillWeight_ThrowsBadRequest(double weight) {
        // Arrange
        job.getRequiredSkills().get(0).setWeight(weight);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(results, never()).save(any());
    }

    @Test
    void rescore_DuplicateRequiredSkillIds_ThrowsBadRequest() {
        // Arrange
        required(1L, "Java duplicate", 1.0, true);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void rescore_RequiredSkillWithoutId_ThrowsBadRequest() {
        // Arrange
        JobRequiredSkill orphan = new JobRequiredSkill();
        orphan.setJob(job);
        orphan.setSkill(new Skills());
        orphan.setWeight(1.0);
        job.getRequiredSkills().add(orphan);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 0.5, -0.1, 1.5, Double.NaN})
    void rescore_InvalidTotalWeight_ThrowsBadRequest(double w1) {
        // Arrange
        job.setW1(w1);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(results, never()).save(any());
    }

    @Test
    void rescore_NegativeMinimumExperience_ThrowsBadRequest() {
        // Arrange
        job.setMinExperienceYears(-1);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.rescore(1L, 2L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    // ---------- Legacy weights ----------

    @Test
    void rescore_LegacyNullSkillWeight_DefaultsToOne() {
        // Arrange
        job.getRequiredSkills().forEach(item -> item.setWeight(null));
        available(1L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0 / 3, cv.getMatchResult().getJaccardScore(), 1e-12);
    }

    @Test
    void rescore_VeryLargeFiniteSkillWeight_ScalesCoverageWithoutOverflow() {
        // Arrange
        job.getRequiredSkills().forEach(item -> item.setWeight(Double.MAX_VALUE));
        available(1L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0 / 3, cv.getMatchResult().getJaccardScore(), 1e-12);
    }

    // ---------- Skipping unready CVs ----------

    @ParameterizedTest
    @EnumSource(value = CVStatus.class, names = {"PENDING", "PARSING", "PARSED_FAILED"})
    void rescore_UnreadyCv_IsSkippedWithoutSaving(CVStatus status) {
        // Arrange
        cv.setStatus(status);

        // Act
        RescoreResult result = service.rescore(1L, 2L);

        // Assert
        assertEquals(0, result.getUpdatedCvs());
        verify(results, never()).save(any());
    }

    // ---------- Ownership ----------

    @Test
    void getScoringStatus_OtherOwner_ThrowsNotFound() {
        // Arrange
        Long jobId = 1L;
        Long ownerId = 999L;

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getScoringStatus(jobId, ownerId));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void rescore_OtherOwner_ThrowsNotFoundWithoutSaving() {
        // Arrange
        Long jobId = 1L;
        Long ownerId = 999L;

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.rescore(jobId, ownerId));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verify(results, never()).save(any());
    }

    @Test
    void scorePending_OtherOwner_ThrowsNotFound() {
        // Arrange
        Long jobId = 1L;
        Long ownerId = 999L;

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.scorePending(jobId, ownerId));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void getRanking_OtherOwner_ThrowsNotFound() {
        // Arrange
        Long jobId = 1L;
        Long ownerId = 999L;
        PageRequest pageable = PageRequest.of(0, 10);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(jobId, ownerId, null, pageable));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void getMatchDetail_OtherOwner_ThrowsNotFound() {
        // Arrange
        Long cvId = 10L;
        Long ownerId = 999L;

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getMatchDetail(cvId, ownerId));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    // ---------- Experience ----------

    @Test
    void rescore_OverlappingExperience_CountsEachYearOnceAndReportsReasons() {
        // Arrange
        job.setMinExperienceYears(4);
        job.setEducationRequirements("Bachelor");
        for (int year : new int[]{2020, 2021}) {
            CVExperience experience = new CVExperience();
            experience.setStartDate(LocalDate.of(year, 1, 1));
            experience.setEndDate(LocalDate.of(year + 2, 1, 1));
            cv.getExperiences().add(experience);
        }
        available(1L, 2L, 3L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));
        List<String> reasons = service.getMatchDetail(10L, 2L).getHardFilterReasons();
        assertEquals(2, reasons.size());
        assertEquals("Chưa xác nhận đủ 4 năm kinh nghiệm", reasons.get(0));
        assertEquals("Chưa xác nhận đáp ứng yêu cầu học vấn", reasons.get(1));
    }

    @Test
    void rescore_ExactCalendarYears_MeetsExperienceRequirement() {
        // Arrange
        job.setMinExperienceYears(2);
        CVExperience experience = new CVExperience();
        experience.setStartDate(LocalDate.of(2022, 1, 1));
        experience.setEndDate(LocalDate.of(2024, 1, 1));
        cv.getExperiences().add(experience);
        available(1L, 2L, 3L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertTrue(cv.getMatchResult().isPassedHardFilter());
        assertEquals(1.0, cv.getMatchResult().getJaccardScore());
    }

    // ---------- Score composition ----------

    @Test
    void rescore_CosineAndEducation_ContributeWeightedTotal() {
        // Arrange
        job.setW1(0.5);
        job.setW2(0.3);
        job.setW3(0.2);
        job.setDescription("Java Spring Boot");
        job.setEducationRequirements("Bachelor");
        CVExperience experience = new CVExperience();
        experience.setDescription("Java Spring Boot");
        cv.getExperiences().add(experience);
        CVEducation education = new CVEducation();
        education.setDegree("Bachelor");
        cv.getEducations().add(education);
        available(1L, 2L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getCosineScore(), 1e-12);
        assertEquals(0.875, cv.getMatchResult().getOverallScore(), 1e-12);
    }

    // ---------- Education ----------

    @ParameterizedTest
    @ValueSource(strings = {"Bachelor", "BSc", "Kỹ sư", "Master", "Doctorate"})
    void rescore_BilingualDegreeAtOrAboveRequirement_PassesEducation(String degree) {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setDegree(degree);
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getEducationScore());
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Associate", "Cao đẳng", "Unknown"})
    void rescore_DegreeBelowRequirement_FailsHardFilter(String degree) {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setDegree(degree);
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(0.0, cv.getMatchResult().getEducationScore());
        assertFalse(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_MissingDegreeWithUniversityKeywordInSchoolName_PassesEducation() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setInstitution("Example University");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getEducationScore());
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_MissingDegreeWithoutSchoolKeyword_DoesNotInferLevelFromMajor() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setInstitution("Example School");
        education.setFieldOfStudy("Bachelor program");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(0.0, cv.getMatchResult().getEducationScore());
        assertFalse(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_CollegeNameWithoutExplicitDegree_MeetsUniversityRequirement() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setInstitution("Example College");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getEducationScore());
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_ExplicitAssociateDegree_StaysBelowUniversityRequirement() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setDegree("Associate");
        education.setInstitution("Example College");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(0.0, cv.getMatchResult().getEducationScore());
        assertFalse(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_JobAllowsInProgress_ExpectedGraduationPassesEducation() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        job.setAllowInProgressEducation(true);
        CVEducation education = new CVEducation();
        education.setInstitution("Hanoi University of Civil Engineering");
        education.setSourceText("Expected graduation: 2027");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getEducationScore());
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_JobAllowsInProgress_LowerLevelStillFailsEducation() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        job.setAllowInProgressEducation(true);
        CVEducation education = new CVEducation();
        education.setDegree("Đang học Cao đẳng");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(0.0, cv.getMatchResult().getEducationScore());
        assertFalse(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_UnfinishedDegree_FailsHardFilter() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setDegree("Bachelor");
        education.setSourceText("Pursuing Bachelor, expected 2028");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertFalse(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_NoEducationRequirement_PassesWithoutEducation() {
        // Arrange
        job.setEducationRequirements("NONE");
        cv.getEducations().clear();
        available(1L, 2L, 3L);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    @Test
    void rescore_LegacyTextEducationRequirement_MatchesDegreeOrField() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Computer Science");
        CVEducation education = new CVEducation();
        education.setDegree("Bachelor");
        education.setFieldOfStudy("Computer Science");
        cv.getEducations().add(education);

        // Act
        service.rescore(1L, 2L);

        // Assert
        assertEquals(1.0, cv.getMatchResult().getEducationScore());
        assertTrue(cv.getMatchResult().isPassedHardFilter());
    }

    // ---------- Pending scoring ----------

    @Test
    void scorePending_UnscoredCv_ScoresIt() {
        // Arrange
        available(1L, 2L, 3L);

        // Act
        RescoreResult result = service.scorePending(1L, 2L);

        // Assert
        assertEquals(1, result.getUpdatedCvs());
        assertEquals(CVStatus.SCORED, cv.getStatus());
        assertNotNull(cv.getMatchResult());
    }

    @Test
    void scorePending_CurrentScore_LeavesResultUntouched() {
        // Arrange
        available(1L, 2L, 3L);
        service.scorePending(1L, 2L);
        LocalDateTime calculatedAt = cv.getMatchResult().getCalculatedAt();

        // Act
        RescoreResult result = service.scorePending(1L, 2L);

        // Assert
        assertEquals(0, result.getUpdatedCvs());
        assertEquals(calculatedAt, cv.getMatchResult().getCalculatedAt());
    }

    @Test
    void scorePending_PreviousAlgorithmVersion_RescoresEducationAutomatically() {
        // Arrange
        available(1L, 2L, 3L);
        job.setEducationRequirements("Đại học");
        CVEducation education = new CVEducation();
        education.setInstitution("Example University");
        cv.getEducations().add(education);
        cv.setStatus(CVStatus.SCORED);
        MatchResult stale = scored(cv, 0.5, 0.5, 0.5);
        stale.setEducationScore(0.0);
        stale.setAlgorithmVersion("weighted-coverage-v2-education-level");

        // Act
        RescoreResult result = service.scorePending(1L, 2L);

        // Assert
        assertEquals(1, result.getUpdatedCvs());
        assertEquals(1.0, stale.getEducationScore());
        assertEquals(ScoringService.ALGORITHM_VERSION, stale.getAlgorithmVersion());
    }

    @Test
    void scorePending_StaleAlgorithmVersion_Recalculates() {
        // Arrange
        available(1L, 2L, 3L);
        service.scorePending(1L, 2L);
        cv.getMatchResult().setAlgorithmVersion(null);

        // Act
        RescoreResult result = service.scorePending(1L, 2L);

        // Assert
        assertEquals(1, result.getUpdatedCvs());
        assertEquals(ScoringService.ALGORITHM_VERSION, cv.getMatchResult().getAlgorithmVersion());
    }

    @Test
    void scorePending_ClosedJob_SkipsScoring() {
        // Arrange
        available(1L, 2L, 3L);
        job.setStatus(JobStatus.CLOSED);

        // Act
        RescoreResult result = service.scorePending(1L, 2L);

        // Assert
        assertEquals(0, result.getUpdatedCvs());
        assertEquals(0, result.getTotalCvs());
        assertEquals("JD đã đóng", result.getMessage());
        verify(results, never()).save(any());
    }

    // ---------- Match detail freshness ----------

    @Test
    void getMatchDetail_StaleAlgorithmVersion_ThrowsConflict() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        cv.getMatchResult().setAlgorithmVersion(null);
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getMatchDetail(10L, 2L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void getMatchDetail_BlankExplanation_ThrowsConflict() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        cv.getMatchResult().setDetailsJson("   ");
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getMatchDetail(10L, 2L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void getMatchDetail_AfterJobChanges_ReturnsPersistedSnapshot() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(results.findDetail(10L, 2L)).thenReturn(Optional.of(cv.getMatchResult()));
        job.setW1(0.5);
        job.getRequiredSkills().get(0).setWeight(99.0);

        // Act
        MatchDetailResponse detail = service.getMatchDetail(10L, 2L);

        // Assert
        assertEquals(1.0, detail.getWeights().skill());
        assertEquals(3.0, detail.getSkillBreakdown().get(0).weight());
        assertTrue(detail.getSkillBreakdown().get(0).matched());
        assertFalse(detail.getSkillBreakdown().get(2).matched());
        assertEquals(0.75, detail.getSkillScore(), 1e-12);
    }

    // ---------- Ranking ----------

    @Test
    void getRanking_nhieuTrang_ganRankTrangDauVaTrangHaiRong() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(results.findAllByJob(1L)).thenReturn(List.of(cv.getMatchResult()));

        // Act
        PageResponse<RankingItem> first = service.getRanking(1L, 2L, null, PageRequest.of(0, 1));
        PageResponse<RankingItem> second = service.getRanking(1L, 2L, null, PageRequest.of(1, 1));

        // Assert
        assertEquals(1, first.getContent().get(0).getRank());
        assertEquals(1, first.getTotalElements());
        assertTrue(second.getContent().isEmpty());
    }

    @Test
    void getRanking_StaleResult_IsExcluded() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        cv.getMatchResult().setAlgorithmVersion(null);
        when(results.findAllByJob(1L)).thenReturn(List.of(cv.getMatchResult()));

        // Act
        PageResponse<RankingItem> page = service.getRanking(1L, 2L, null, PageRequest.of(0, 10));

        // Assert
        assertTrue(page.getContent().isEmpty());
        assertEquals(0, page.getTotalElements());
    }

    @ParameterizedTest
    @CsvSource({"true, 1", "false, 0"})
    void getRanking_coTimKiemVaLocCung_apDungTruocKhiPhanTrang(boolean passed, long expected) {
        // Arrange
        cv.setCandidateName("Nguyễn Minh An");
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(results.findAllByJob(1L)).thenReturn(List.of(cv.getMatchResult()));
        RankingFilter filter = RankingFilter.builder().query("nguyen minh").passedHardFilter(passed)
                .minScore(0.7).maxScore(1.0).build();

        // Act
        long total = service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)).getTotalElements();

        // Assert
        assertEquals(expected, total);
    }

    @Test
    void getRanking_SortByCosineAscending_ReturnsLowestScoreFirst() {
        // Arrange
        CVs other = scoredCv(20L, "Other");
        MatchResult low = scored(other, 0.4, 0.4, 0.2);
        MatchResult high = scored(cv, 0.8, 0.8, 0.9);
        when(results.findAllByJob(1L)).thenReturn(List.of(high, low));
        RankingFilter filter = RankingFilter.builder().sortBy("COSINE").sortOrder("ASC").build();

        // Act
        PageResponse<RankingItem> page = service.getRanking(1L, 2L, filter, PageRequest.of(0, 10));

        // Assert
        assertEquals(20L, page.getContent().get(0).getCvId());
        assertEquals(10L, page.getContent().get(1).getCvId());
    }

    @Test
    void getRanking_LegacyJaccardSort_MapsToWeightedCoverage() {
        // Arrange
        CVs other = scoredCv(20L, "Other");
        MatchResult low = scored(other, 0.4, 0.2, 0.4);
        MatchResult high = scored(cv, 0.8, 0.9, 0.8);
        when(results.findAllByJob(1L)).thenReturn(List.of(low, high));
        RankingFilter filter = RankingFilter.builder().sortBy("JACCARD").build();

        // Act
        PageResponse<RankingItem> page = service.getRanking(1L, 2L, filter, PageRequest.of(0, 10));

        // Assert
        assertEquals(10L, page.getContent().get(0).getCvId());
        assertEquals(20L, page.getContent().get(1).getCvId());
    }

    @Test
    void getRanking_InvertedScoreRange_ThrowsBadRequest() {
        // Arrange
        RankingFilter filter = RankingFilter.builder().minScore(0.9).maxScore(0.1).build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void getRanking_PageSizeAboveLimit_ThrowsBadRequest() {
        // Arrange
        PageRequest page = PageRequest.of(0, 101);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, null, page));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void getRanking_QueryLongerThan255_ThrowsBadRequest() {
        // Arrange
        RankingFilter filter = RankingFilter.builder().query("a".repeat(256)).build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @ParameterizedTest
    @ValueSource(doubles = {1.5, -0.1, Double.NaN})
    void getRanking_ScoreFilterOutOfRange_ThrowsBadRequest(double score) {
        // Arrange
        RankingFilter filter = RankingFilter.builder().minScore(score).build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void getRanking_InvalidSortBy_ThrowsBadRequest() {
        // Arrange
        when(results.findAllByJob(1L)).thenReturn(List.of());
        RankingFilter filter = RankingFilter.builder().sortBy("SALARY").build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void getRanking_InvalidSortOrder_ThrowsBadRequest() {
        // Arrange
        when(results.findAllByJob(1L)).thenReturn(List.of());
        RankingFilter filter = RankingFilter.builder().sortOrder("UP").build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getRanking(1L, 2L, filter, PageRequest.of(0, 1)));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    // ---------- Scoring status ----------

    @Test
    void getScoringStatus_CvWithoutResult_CountsAsUnscored() {
        // Arrange
        job.getCvs().add(cv);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.totalCvs());
        assertEquals(1, status.readyCvs());
        assertEquals(1, status.unscoredCvs());
    }

    @Test
    void getScoringStatus_CurrentResult_CountsAsCurrentAndPassed() {
        // Arrange
        job.getCvs().add(cv);
        available(1L, 2L, 3L);
        service.rescore(1L, 2L);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.currentCvs());
        assertEquals(1, status.passedCvs());
        assertEquals(0, status.unscoredCvs());
        assertEquals(0, status.staleCvs());
        assertEquals(0, status.hardFailedCvs());
    }

    @Test
    void getScoringStatus_StaleResult_CountsAsStale() {
        // Arrange
        job.getCvs().add(cv);
        available(1L, 2L, 3L);
        service.rescore(1L, 2L);
        cv.getMatchResult().setAlgorithmVersion(null);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.staleCvs());
        assertEquals(0, status.currentCvs());
    }

    @Test
    void getScoringStatus_ParsingCv_CountsParsingAndNotReady() {
        // Arrange
        cv.setStatus(CVStatus.PARSING);
        job.getCvs().add(cv);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.parsingCvs());
        assertEquals(0, status.readyCvs());
        assertEquals(0, status.unscoredCvs());
    }

    @Test
    void getScoringStatus_PendingCv_CountsPending() {
        // Arrange
        cv.setStatus(CVStatus.PENDING);
        job.getCvs().add(cv);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.pendingCvs());
        assertEquals(0, status.readyCvs());
    }

    @Test
    void getScoringStatus_FailedCv_CountsParseFailed() {
        // Arrange
        cv.setStatus(CVStatus.PARSED_FAILED);
        job.getCvs().add(cv);

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, 2L);

        // Assert
        assertEquals(1, status.parseFailedCvs());
        assertEquals(0, status.readyCvs());
    }

    // ---------- Org-wide read scope ----------

    @Test
    void getRanking_WithoutOwner_ReadsOrgWideScope() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(jobs.findById(1L)).thenReturn(Optional.of(job));
        when(results.findAllByJob(1L)).thenReturn(List.of(cv.getMatchResult()));

        // Act
        PageResponse<RankingItem> page = service.getRanking(1L, null, null, PageRequest.of(0, 10));

        // Assert
        assertEquals(1, page.getTotalElements());
    }

    @Test
    void getScoringStatus_WithoutOwner_ReadsOrgWideScope() {
        // Arrange
        when(jobs.findById(1L)).thenReturn(Optional.of(job));

        // Act
        ScoringStatusResponse status = service.getScoringStatus(1L, null);

        // Assert
        assertEquals(0, status.totalCvs());
        assertEquals(ScoringService.ALGORITHM_VERSION, status.algorithmVersion());
    }

    @Test
    void getMatchDetail_WithoutOwner_ReadsOrgWideScope() {
        // Arrange
        available(1L, 2L);
        service.rescore(1L, 2L);
        when(results.findDetailByCvId(10L)).thenReturn(Optional.of(cv.getMatchResult()));

        // Act
        MatchDetailResponse detail = service.getMatchDetail(10L, null);

        // Assert
        assertEquals(0.75, detail.getSkillScore(), 1e-12);
    }

    // ---------- Config delegation ----------

    @Test
    void updateConfig_Request_DelegatesToJobService() {
        // Arrange
        ScoringConfigRequest request = new ScoringConfigRequest();
        ScoringConfigResponse expected = new ScoringConfigResponse();
        when(jobService.updateConfig(1L, request, 2L)).thenReturn(expected);

        // Act
        ScoringConfigResponse response = service.updateConfig(1L, request, 2L);

        // Assert
        assertSame(expected, response);
        verify(jobService).updateConfig(1L, request, 2L);
    }
}
