package ATS.controller;

import ATS.dto.*;
import ATS.entities.User;
import ATS.enums.JobStatus;
import ATS.security.SecurityUtils;
import ATS.service.JobService;
import ATS.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/jobs")
@RequiredArgsConstructor
public class JobController {
    private final JobService jobs;
    private final UserService users;

    private User currentUser(Authentication authentication) {
        return SecurityUtils.requireUser(authentication, users);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    public ResponseEntity<JobResponse> create(@RequestBody JobRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(jobs.createJob(request, currentUser(auth).getId()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('JOB_READ')")
    public Page<JobSummaryResponse> list(Pageable pageable, Authentication auth) {
        return jobs.listJobsByUserId(SecurityUtils.scopedReadUserId(currentUser(auth)), pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public JobDetailResponse detail(@PathVariable Long id, Authentication auth) {
        return jobs.getJob(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    public JobResponse update(@PathVariable Long id, @RequestBody JobRequest request, Authentication auth) {
        return jobs.updateJob(id, request, SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    public JobResponse status(@PathVariable Long id, @RequestBody StatusRequest request, Authentication auth) {
        return jobs.changeStatus(id, request.status(), SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication auth) {
        jobs.deleteJob(id, SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    @GetMapping("/{id}/skills")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public List<JobSkillResponse> skills(@PathVariable Long id, Authentication auth) {
        return jobs.getRequiredSkills(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @PutMapping("/{id}/skills")
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    public JobResponse skills(@PathVariable Long id, @RequestBody List<JobSkillRequest> items, Authentication auth) {
        return jobs.replaceRequiredSkills(id, items, SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    @GetMapping("/{id}/scoring-config")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public ScoringConfigResponse config(@PathVariable Long id, Authentication auth) {
        return jobs.getConfig(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @PutMapping("/{id}/scoring-config")
    @PreAuthorize("hasAuthority('JOB_WRITE')")
    public ScoringConfigResponse config(@PathVariable Long id, @RequestBody ScoringConfigRequest request,
                                        Authentication auth) {
        return jobs.updateConfig(id, request, SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    public record StatusRequest(JobStatus status) {}
}
