package ATS.controller;

import ATS.dto.*;
import ATS.security.RecruitmentAccess;
import ATS.service.ScoringService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** Các API nhận yêu cầu HTTP và chuyển việc tính điểm sang ScoringService. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ScoringController {
    private final ScoringService scoring;
    private final RecruitmentAccess access;

    @PostMapping("/jobs/{id}/rescore")
    // Chấm cả đợt CV của JD trong một transaction, trả số lượng đã cập nhật và bỏ qua.
    public RescoreResult rescore(@PathVariable Long id, Authentication auth) {
        return scoring.rescore(id, access.jobOwnerScope(id, auth));
    }

    @GetMapping("/jobs/{id}/ranking")
    // filter nhận minScore, maxScore, sortBy, sortOrder; pageable nhận page và size.
    public PageResponse<RankingItem> ranking(@PathVariable Long id, @ModelAttribute RankingFilter filter,
                                            Pageable pageable, Authentication auth) {
        return scoring.getRanking(id, access.jobOwnerScope(id, auth), filter, pageable);
    }

    @GetMapping("/jobs/{id}/scoring-status")
    public ScoringStatusResponse status(@PathVariable Long id, Authentication auth) {
        return scoring.getScoringStatus(id, access.jobOwnerScope(id, auth));
    }

    @GetMapping(value = "/jobs/{id}/ranking/export", produces = "text/csv;charset=UTF-8")
    public org.springframework.http.ResponseEntity<String> export(@PathVariable Long id,
            @ModelAttribute RankingFilter filter, Authentication auth) {
        var result = scoring.getRanking(id, access.jobOwnerScope(id, auth), filter, Pageable.unpaged());
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=ranking-" + id + ".csv")
                .body(ATS.service.RankingCsv.write(result.getContent()));
    }

    @GetMapping("/cvs/{id}/match")
    // Đọc bản chụp điểm đã lưu, kèm kỹ năng đạt/thiếu và lý do không qua lọc cứng.
    public MatchDetailResponse detail(@PathVariable Long id, Authentication auth) {
        return scoring.getMatchDetail(id, access.cvOwnerScope(id, auth));
    }
}
