package ATS.controller;

import ATS.dto.*;
import ATS.entities.User;
import ATS.security.SecurityUtils;
import ATS.service.ScoringService;
import ATS.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Các API nhận yêu cầu HTTP và chuyển việc tính điểm sang ScoringService. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ScoringController {
    private final ScoringService scoring;
    private final UserService users;

    private User currentUser(Authentication authentication) {
        return SecurityUtils.requireUser(authentication, users);
    }

    @PostMapping("/jobs/{id}/rescore")
    @PreAuthorize("hasAuthority('SCORING_RUN')")
    public RescoreResult rescore(@PathVariable Long id, Authentication auth) {
        return scoring.rescore(id, SecurityUtils.scopedWriteUserId(currentUser(auth)));
    }

    @GetMapping("/jobs/{id}/ranking")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public PageResponse<RankingItem> ranking(@PathVariable Long id, @ModelAttribute RankingFilter filter,
                                            Pageable pageable, Authentication auth) {
        return scoring.getRanking(id, SecurityUtils.scopedReadUserId(currentUser(auth)), filter, pageable);
    }

    @GetMapping("/jobs/{id}/scoring-status")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public ScoringStatusResponse status(@PathVariable Long id, Authentication auth) {
        return scoring.getScoringStatus(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }

    @GetMapping(value = "/jobs/{id}/ranking/export", produces = "text/csv;charset=UTF-8")
    @PreAuthorize("hasAuthority('SCORING_EXPORT')")
    public org.springframework.http.ResponseEntity<String> export(@PathVariable Long id,
            @ModelAttribute RankingFilter filter, Authentication auth) {
        var result = scoring.getRanking(id, SecurityUtils.scopedReadUserId(currentUser(auth)), filter, Pageable.unpaged());
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=ranking-" + id + ".csv")
                .body(ATS.service.RankingCsv.write(result.getContent()));
    }

    @GetMapping("/cvs/{id}/match")
    @PreAuthorize("hasAuthority('JOB_READ')")
    public MatchDetailResponse detail(@PathVariable Long id, Authentication auth) {
        return scoring.getMatchDetail(id, SecurityUtils.scopedReadUserId(currentUser(auth)));
    }
}
