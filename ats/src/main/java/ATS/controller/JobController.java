package ATS.controller;

import ATS.dto.*;
import ATS.enums.JobStatus;
import ATS.enums.Role;
import ATS.security.RecruitmentAccess;
import ATS.service.JobService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/jobs")
@RequiredArgsConstructor
public class JobController {
    private final JobService jobs;
    private final RecruitmentAccess access;

    @PostMapping
    public ResponseEntity<JobResponse> create(@RequestBody JobRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jobs.createJob(request, access.currentUser(auth).getId()));
    }

    @GetMapping
    public Page<JobSummaryResponse> list(Pageable pageable, Authentication auth) {
        var actor = access.currentUser(auth);
        return actor.getRole() == Role.ADMIN
                ? jobs.listAllJobs(pageable)
                : jobs.listJobsByUserId(actor.getId(), pageable);
    }

    @GetMapping("/{id}")
    public JobDetailResponse detail(@PathVariable Long id, Authentication auth) {
        return jobs.getJob(id, access.jobOwnerScope(id, auth));
    }

    @PutMapping("/{id}")
    public JobResponse update(@PathVariable Long id, @RequestBody JobRequest request, Authentication auth) {
        return jobs.updateJob(id, request, access.jobOwnerScope(id, auth));
    }

    @PatchMapping("/{id}/status")
    public JobResponse status(@PathVariable Long id, @RequestBody StatusRequest request, Authentication auth) {
        return jobs.changeStatus(id, request.status(), access.jobOwnerScope(id, auth));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        jobs.deleteJob(id, access.jobOwnerScope(id, auth));
    }

    @GetMapping("/{id}/skills")
    public List<JobSkillResponse> skills(@PathVariable Long id, Authentication auth) {
        return jobs.getRequiredSkills(id, access.jobOwnerScope(id, auth));
    }

    @PutMapping("/{id}/skills")
    public JobResponse skills(@PathVariable Long id, @RequestBody List<JobSkillRequest> items, Authentication auth) {
        return jobs.replaceRequiredSkills(id, items, access.jobOwnerScope(id, auth));
    }

    @GetMapping("/{id}/scoring-config")
    public ScoringConfigResponse config(@PathVariable Long id, Authentication auth) {
        return jobs.getConfig(id, access.jobOwnerScope(id, auth));
    }

    @PutMapping("/{id}/scoring-config")
    public ScoringConfigResponse config(@PathVariable Long id, @RequestBody ScoringConfigRequest request,
                                        Authentication auth) {
        return jobs.updateConfig(id, request, access.jobOwnerScope(id, auth));
    }

    public record StatusRequest(JobStatus status) {}
}
