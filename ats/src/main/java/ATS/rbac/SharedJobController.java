package ATS.rbac;

import ATS.dto.*;
import ATS.enums.CVStatus;
import ATS.rbac.SharedJobService.*;
import ATS.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * API chia sẻ JD và truy cập JD được chia sẻ — kết hợp RBAC Permission + Row-level Security.
 */
@RestController
@RequestMapping("/api/v1/shared-jobs")
@Tag(name = "Shared Jobs (Row-level RBAC)", description = "Chia sẻ JD và truy cập JD theo vai trò ngữ cảnh (VIEWER / REVIEWER)")
public class SharedJobController {

    private final SharedJobService service;
    private final FileStorageService storage;

    public SharedJobController(SharedJobService service, FileStorageService storage) {
        this.service = service;
        this.storage = storage;
    }

    private static String actor(Authentication auth) {
        if (auth == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return auth.getName();
    }

    // ---- Quản lý chia sẻ (chủ JD) ----

    @Operation(summary = "Danh sách người được chia sẻ một JD (chỉ chủ JD)")
    @RequirePermission(PermissionCodes.JOBS_SHARE)
    @GetMapping("/manage/{jobId}/members")
    public List<JobMemberResponse> members(@PathVariable Long jobId, Authentication auth) {
        return service.listMembers(jobId, actor(auth));
    }

    @Operation(summary = "Chia sẻ JD cho tài khoản khác với mức VIEWER hoặc REVIEWER (chỉ chủ JD)")
    @RequirePermission(PermissionCodes.JOBS_SHARE)
    @PostMapping("/manage/{jobId}/members")
    public JobMemberResponse share(@PathVariable Long jobId, @RequestBody ShareJobRequest request, Authentication auth) {
        return service.shareJob(jobId, request, actor(auth));
    }

    @Operation(summary = "Thu hồi quyền truy cập JD đã chia sẻ (chỉ chủ JD)")
    @RequirePermission(PermissionCodes.JOBS_SHARE)
    @DeleteMapping("/manage/{jobId}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable Long jobId, @PathVariable Long userId, Authentication auth) {
        service.revokeShare(jobId, userId, actor(auth));
    }

    // ---- Truy cập JD được chia sẻ ----

    @Operation(summary = "Danh sách JD được chia sẻ cho tài khoản hiện tại")
    @RequirePermission(PermissionCodes.JOBS_VIEW)
    @GetMapping
    public List<SharedJobSummary> listShared(Authentication auth) {
        return service.listSharedWithMe(actor(auth));
    }

    @Operation(summary = "Chi tiết một JD được chia sẻ")
    @RequirePermission(PermissionCodes.JOBS_VIEW)
    @GetMapping("/{jobId}")
    public SharedJobDetail detail(@PathVariable Long jobId, Authentication auth) {
        return service.getSharedJob(jobId, actor(auth));
    }

    @Operation(summary = "Danh sách CV của JD được chia sẻ")
    @RequirePermission(PermissionCodes.CVS_VIEW)
    @GetMapping("/{jobId}/cvs")
    public CvQueueResponse cvs(@PathVariable Long jobId, @RequestParam(required = false) CVStatus status,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "10") int size, Authentication auth) {
        return service.listCvs(jobId, status, page, size, actor(auth));
    }

    @Operation(summary = "Chi tiết trích xuất CV trong JD được chia sẻ")
    @RequirePermission(PermissionCodes.CVS_VIEW)
    @GetMapping("/{jobId}/cvs/{cvId}")
    public CvExtractionDetail cvDetail(@PathVariable Long jobId, @PathVariable Long cvId, Authentication auth) {
        return service.cvDetail(jobId, cvId, actor(auth));
    }

    @Operation(summary = "Tải PDF gốc của CV trong JD được chia sẻ")
    @RequirePermission(PermissionCodes.CVS_VIEW)
    @GetMapping(value = "/{jobId}/cvs/{cvId}/file", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<StreamingResponseBody> cvFile(@PathVariable Long jobId, @PathVariable Long cvId,
                                                        Authentication auth) {
        var file = service.cvFile(jobId, cvId, actor(auth));
        InputStream input;
        try {
            input = storage.getFile(file.path());
        } catch (FileStorageService.FileStorageException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Không tải được PDF gốc, hãy thử lại", e);
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.filename().replaceAll("[\\r\\n]", "_"), StandardCharsets.UTF_8).build().toString())
                .body(output -> { try (input) { input.transferTo(output); } });
    }

    @Operation(summary = "Bảng xếp hạng ứng viên của JD được chia sẻ")
    @RequirePermission(PermissionCodes.RANKING_VIEW)
    @GetMapping("/{jobId}/ranking")
    public PageResponse<RankingItem> ranking(@PathVariable Long jobId, @ModelAttribute RankingFilter filter,
                                             Pageable pageable, Authentication auth) {
        return service.ranking(jobId, filter, pageable, actor(auth));
    }

    @Operation(summary = "Chi tiết điểm khớp CV trong JD được chia sẻ")
    @RequirePermission(PermissionCodes.RANKING_VIEW)
    @GetMapping("/{jobId}/cvs/{cvId}/match")
    public MatchDetailResponse matchDetail(@PathVariable Long jobId, @PathVariable Long cvId, Authentication auth) {
        return service.matchDetail(jobId, cvId, actor(auth));
    }

    @Operation(summary = "Xem đánh giá HR của CV trong JD được chia sẻ")
    @RequirePermission(PermissionCodes.CVS_VIEW)
    @GetMapping("/{jobId}/cvs/{cvId}/review")
    public CvReviewResponse getReview(@PathVariable Long jobId, @PathVariable Long cvId, Authentication auth) {
        return service.getReview(jobId, cvId, actor(auth));
    }

    @Operation(summary = "Cập nhật đánh giá HR cho CV trong JD được chia sẻ (cần quyền cvs.review VÀ mức REVIEWER)")
    @RequirePermission(PermissionCodes.CVS_REVIEW)
    @PutMapping("/{jobId}/cvs/{cvId}/review")
    public CvReviewResponse saveReview(@PathVariable Long jobId, @PathVariable Long cvId,
                                       @RequestBody CvReviewRequest request, Authentication auth) {
        return service.saveReview(jobId, cvId, request, actor(auth));
    }
}
