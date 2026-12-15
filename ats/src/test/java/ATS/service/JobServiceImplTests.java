package ATS.service;

import ATS.dto.JobRequest;
import ATS.dto.JobSkillRequest;
import ATS.dto.ScoringConfigRequest;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.entities.JobRequiredSkill;
import ATS.entities.MatchResult;
import ATS.entities.Skills;
import ATS.entities.User;
import ATS.enums.JobStatus;
import ATS.repository.JobRepository;
import ATS.repository.SkillRepository;
import ATS.repository.UserRepository;
import ATS.service.impl.JobServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobServiceImplTests {
    private JobRepository jobs;
    private SkillRepository skills;
    private UserRepository users;
    private JobServiceImpl service;
    private Job job;

    @BeforeEach
    void setUp() {
        jobs = mock(JobRepository.class);
        skills = mock(SkillRepository.class);
        users = mock(UserRepository.class);

        service = new JobServiceImpl(jobs, skills, users);
        job = new Job();
        job.setJobId(10L);

        when(jobs.findByJobIdAndUserId(10L, 1L)).thenReturn(Optional.of(job));
        when(jobs.findOwnedForUpdate(10L, 1L)).thenReturn(Optional.of(job));
    }

    private ScoringConfigRequest weights(Double w1, Double w2, Double w3) {
        return new ScoringConfigRequest(w1, w2, w3, null, null);
    }

    private void addScoredCv(Job target) {
        CVs cv = new CVs();
        MatchResult score = new MatchResult();
        score.setAlgorithmVersion(ScoringService.ALGORITHM_VERSION);
        cv.setMatchResult(score);
        target.getCvs().add(cv);
    }

    @Test
    void getJob_anotherOwner_throwsNotFoundWithoutReadingSkills() {
        // Arrange
        when(jobs.findByJobIdAndUserId(10L, 2L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getJob(10L, 2L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(skills);
    }

    @Test
    void updateConfig_anotherOwner_throwsNotFound() {
        // Arrange
        when(jobs.findOwnedForUpdate(10L, 2L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateConfig(10L, weights(0.5, 0.3, 0.2), 2L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void deleteJob_anotherOwner_throwsNotFound() {
        // Arrange
        when(jobs.findOwnedForUpdate(10L, 2L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.deleteJob(10L, 2L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals(JobStatus.OPEN, job.getStatus());
    }

    @Test
    void deleteJob_ownedJob_closesWithoutRemovingCvsOrScores() {
        // Arrange
        addScoredCv(job);

        // Act
        service.deleteJob(10L, 1L);

        // Assert
        assertEquals(JobStatus.CLOSED, job.getStatus());
        assertEquals(1, job.getCvs().size());
        assertEquals(ScoringService.ALGORITHM_VERSION, job.getCvs().get(0).getMatchResult().getAlgorithmVersion());
        verify(jobs, never()).delete(any(Job.class));
    }

    @Test
    void deleteJob_calledTwice_remainsClosedAndIdempotent() {
        // Arrange
        addScoredCv(job);

        // Act
        service.deleteJob(10L, 1L);
        service.deleteJob(10L, 1L);

        // Assert
        assertEquals(JobStatus.CLOSED, job.getStatus());
        assertEquals(1, job.getCvs().size());
        verify(jobs, never()).delete(any(Job.class));
    }

    @ParameterizedTest(name = "[{index}] jaccardWeight={0}")
    @NullSource
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, -0.1, 1.1})
    void updateConfig_invalidJaccardWeight_throwsBadRequestAndKeepsConfiguration(Double invalidWeight) {
        // Arrange
        job.setW1(0.5);
        job.setW2(0.3);
        job.setW3(0.2);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateConfig(10L, weights(invalidWeight, 0.3, 0.2), 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(0.5, job.getW1());
        assertEquals(0.3, job.getW2());
        assertEquals(0.2, job.getW3());
    }

    @Test
    void updateConfig_weightsDoNotSumToOne_throwsBadRequest() {
        // Arrange
        job.setW1(0.5);
        job.setW2(0.3);
        job.setW3(0.2);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateConfig(10L, weights(0.5, 0.3, 0.3), 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(0.5, job.getW1());
    }

    @Test
    void updateConfig_unsupportedSupportFlags_throwsBadRequest() {
        // Arrange
        ScoringConfigRequest request = ScoringConfigRequest.builder()
                .jaccardWeight(0.5).cosineWeight(0.3).educationWeight(0.2)
                .minPassScore(0.7).build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateConfig(10L, request, 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(0.0, job.getW1());
    }

    @Test
    void updateConfig_validWeights_updatesAllThreeWeights() {
        // Arrange
        job.setW1(0.5);
        job.setW2(0.3);
        job.setW3(0.2);

        // Act
        var response = service.updateConfig(10L, weights(0.6, 0.3, 0.1), 1L);

        // Assert
        assertEquals(0.6, job.getW1());
        assertEquals(0.3, job.getW2());
        assertEquals(0.1, job.getW3());
        assertEquals(0.6, response.getJaccardWeight());
        assertEquals(10L, response.getJobId());
    }

    @Test
    void updateConfig_existingScores_invalidatesAlgorithmVersion() {
        // Arrange
        addScoredCv(job);
        MatchResult result = job.getCvs().get(0).getMatchResult();

        // Act
        service.updateConfig(10L, weights(0.5, 0.3, 0.2), 1L);

        // Assert
        assertNull(result.getAlgorithmVersion());
    }

    @Test
    void getRequiredSkills_legacyNullWeight_returnsDefaultWeight() {
        // Arrange
        Skills skill = new Skills();
        skill.setSkillId(20L);
        skill.setCanonicalName("Java");
        JobRequiredSkill existing = new JobRequiredSkill();
        existing.setJob(job);
        existing.setSkill(skill);
        existing.setWeight(null);
        job.getRequiredSkills().add(existing);

        // Act
        var responses = service.getRequiredSkills(10L, 1L);

        // Assert
        assertEquals(1, responses.size());
        assertEquals(1.0, responses.get(0).getWeight());
        assertEquals("Java", responses.get(0).getSkillName());
    }

    @Test
    void replaceRequiredSkills_existingAssociation_reusesCompositeKeyAndUpdatesFields() {
        // Arrange
        Skills skill = new Skills();
        skill.setSkillId(20L);
        skill.setCanonicalName("Java");
        JobRequiredSkill existing = new JobRequiredSkill();
        existing.setJob(job);
        existing.setSkill(skill);
        existing.setWeight(null);
        existing.setMandatory(true);
        job.getRequiredSkills().add(existing);
        when(skills.findById(20L)).thenReturn(Optional.of(skill));
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        JobSkillRequest request = new JobSkillRequest(20L, false, 2.0);

        // Act
        service.replaceRequiredSkills(10L, List.of(request), 1L);
        service.replaceRequiredSkills(10L, List.of(request), 1L);

        // Assert
        assertEquals(1, job.getRequiredSkills().size());
        assertSame(existing, job.getRequiredSkills().get(0));
        assertFalse(existing.isMandatory());
        assertEquals(2.0, existing.getWeight());
    }

    @Test
    void replaceRequiredSkills_emptyList_clearsAllAssociations() {
        // Arrange
        Skills skill = new Skills();
        skill.setSkillId(20L);
        JobRequiredSkill existing = new JobRequiredSkill();
        existing.setJob(job);
        existing.setSkill(skill);
        job.getRequiredSkills().add(existing);
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);

        // Act
        service.replaceRequiredSkills(10L, List.of(), 1L);

        // Assert
        assertTrue(job.getRequiredSkills().isEmpty());
    }

    @Test
    void replaceRequiredSkills_duplicateSkillId_throwsBadRequest() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        Skills existing = new Skills();
        existing.setSkillId(20L);
        when(skills.findById(20L)).thenReturn(Optional.of(existing));
        List<JobSkillRequest> items = List.of(
                new JobSkillRequest(20L, true, 1.0),
                new JobSkillRequest(20L, true, 1.0));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.replaceRequiredSkills(10L, items, 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(skills, times(1)).findById(20L);
    }

    @Test
    void replaceRequiredSkills_nonPositiveWeight_throwsBadRequest() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.replaceRequiredSkills(10L,
                        List.of(new JobSkillRequest(20L, true, 0.0)), 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(skills, never()).findById(any());
    }

    @Test
    void replaceRequiredSkills_unknownSkill_throwsBadRequest() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        when(skills.findById(999L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.replaceRequiredSkills(10L,
                        List.of(new JobSkillRequest(999L, true, 1.0)), 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void listAllJobs_noOwnerFilter_returnsEveryJobOrgWide() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        job.setTitle("Java Backend");
        when(jobs.findAll(PageRequest.of(0, 10))).thenReturn(new PageImpl<>(List.of(job)));

        // Act
        var page = service.listAllJobs(PageRequest.of(0, 10));

        // Assert
        assertEquals(1, page.getTotalElements());
        assertEquals("Java Backend", page.getContent().get(0).getTitle());
        verify(jobs, never()).findByUserId(any(), any());
    }

    @Test
    void getJob_ownerReadsOwnJob_returnsDetailFromOwnerScopedQuery() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        job.setTitle("Java Backend");

        // Act
        var detail = service.getJob(10L, 1L);

        // Assert
        assertEquals(1L, detail.getUserId());
        assertEquals("Java Backend", detail.getTitle());
        verify(jobs, never()).findById(any());
    }

    @Test
    void updateJob_allowInProgressEnabled_savesFlagAndInvalidatesScores() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        addScoredCv(job);
        MatchResult result = job.getCvs().get(0).getMatchResult();
        JobRequest request = JobRequest.builder().title("Backend Intern")
                .educationRequirements("UNIVERSITY").allowInProgressEducation(true).build();

        // Act
        var response = service.updateJob(10L, request, 1L);

        // Assert
        assertTrue(response.isAllowInProgressEducation());
        assertTrue(service.getJob(10L, 1L).isAllowInProgressEducation());
        assertNull(result.getAlgorithmVersion());
    }

    @Test
    void updateJob_nullAllowInProgress_keepsPreviouslySavedPolicy() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        job.setAllowInProgressEducation(true);
        JobRequest request = JobRequest.builder().title("Backend Intern")
                .educationRequirements("UNIVERSITY").build();

        // Act
        var response = service.updateJob(10L, request, 1L);

        // Assert
        assertTrue(response.isAllowInProgressEducation());
        assertTrue(job.isAllowInProgressEducation());
    }

    @Test
    void updateJob_educationRequirementNone_forcesStudyPolicyOff() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        job.setUser(owner);
        job.setAllowInProgressEducation(true);
        JobRequest request = JobRequest.builder().title("Backend Intern")
                .educationRequirements("NONE").allowInProgressEducation(true).build();

        // Act
        var response = service.updateJob(10L, request, 1L);

        // Assert
        assertFalse(response.isAllowInProgressEducation());
        assertEquals("NONE", job.getEducationRequirements());
    }

    @Test
    void createJob_bothSkillListsPresent_throwsBadRequest() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        when(users.findById(1L)).thenReturn(Optional.of(owner));
        JobRequest conflicting = JobRequest.builder()
                .title("Title")
                .requiredSkills(List.of(new JobSkillRequest(20L, true, 1.0)))
                .requiredSkillIds(List.of(20L))
                .build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.createJob(conflicting, 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(jobs, never()).saveAndFlush(any(Job.class));
    }

    @Test
    void updateJob_negativeExperience_throwsBadRequest() {
        // Arrange
        JobRequest request = JobRequest.builder().title("Title").minExperienceYears(-1).build();

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateJob(10L, request, 1L));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertNull(job.getTitle());
    }

    @Test
    void createJob_validRequest_persistsAndReturnsSummary() {
        // Arrange
        User owner = new User();
        owner.setId(1L);
        when(users.findById(1L)).thenReturn(Optional.of(owner));
        JobRequest request = JobRequest.builder().title("  Java Backend  ").build();

        // Act
        var response = service.createJob(request, 1L);

        // Assert
        assertEquals("Java Backend", response.getTitle());
        assertEquals(1L, response.getUserId());
        verify(jobs).saveAndFlush(any(Job.class));
    }
}
