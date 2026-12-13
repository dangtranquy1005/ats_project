package ATS.rbac;

import ATS.dto.*;
import ATS.entities.CVs;
import ATS.entities.Job;
import ATS.entities.User;
import ATS.enums.CVStatus;
import ATS.enums.JobStatus;
import ATS.enums.UserStatus;
import ATS.rbac.entity.JobAccessLevel;
import ATS.rbac.entity.JobMember;
import ATS.rbac.repository.JobMemberRepository;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import ATS.repository.UserRepository;
import ATS.service.CvQueryService;
import ATS.service.CvReviewService;
import ATS.service.JobService;
import ATS.service.ScoringService;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Kết hợp RBAC (Permission) với Row-level Security & Context-scoped Role cho từng JD (mục 5.3 & 6.3.1).
 * <ul>
 *   <li>Chủ sở hữu JD (có quyền {@code jobs.share}) chia sẻ JD cho đồng nghiệp / hội đồng phỏng vấn
 *       với mức {@link JobAccessLevel#VIEWER} hoặc {@link JobAccessLevel#REVIEWER}.</li>
 *   <li>Người được chia sẻ chỉ xem/đánh giá được ĐÚNG các JD nằm trong {@code tbl_job_members} của mình,
 *       không cần sửa đổi các service/controller sở hữu cũ.</li>
 * </ul>
 */
@Service
public class SharedJobService {

    public record ShareJobRequest(String email, JobAccessLevel accessLevel) {}

    public record JobMemberResponse(Long userId, String email, String fullName,
                                    JobAccessLevel accessLevel, String grantedBy, LocalDateTime grantedAt) {}

    public record SharedJobSummary(Long jobId, String title, JobStatus status, String ownerEmail,
                                   String ownerName, JobAccessLevel accessLevel, int totalApplications,
                                   LocalDateTime createdAt) {}

    public record SharedJobDetail(JobDetailResponse job, JobAccessLevel accessLevel, String ownerEmail) {}

    private final JobMemberRepository members;
    private final JobRepository jobs;
    private final CVRepository cvs;
    private final UserRepository users;
    private final JobService jobService;
    private final CvQueryService cvQueryService;
    private final ScoringService scoringService;
    private final CvReviewService cvReviewService;
    private final RbacAdminService adminService;

    public SharedJobService(JobMemberRepository members, JobRepository jobs, CVRepository cvs,
                            UserRepository users, JobService jobService, CvQueryService cvQueryService,
                            ScoringService scoringService, CvReviewService cvReviewService,
                            RbacAdminService adminService) {
        this.members = members;
        this.jobs = jobs;
        this.cvs = cvs;
        this.users = users;
        this.jobService = jobService;
        this.cvQueryService = cvQueryService;
        this.scoringService = scoringService;
        this.cvReviewService = cvReviewService;
        this.adminService = adminService;
    }

    // ===================== Quản lý chia sẻ (chủ JD) =====================

    @Transactional(readOnly = true)
    public List<JobMemberResponse> listMembers(Long jobId, String actorEmail) {
        User owner = requireUser(actorEmail);
        jobs.findByJobIdAndUserId(jobId, owner.getId())
                .orElseThrow(() -> notFound("Không tìm thấy JD thuộc tài khoản của bạn"));
        return members.findByJobId(jobId).stream().map(SharedJobService::toMemberResponse).toList();
    }

    @Transactional
    public JobMemberResponse shareJob(Long jobId, ShareJobRequest request, String actorEmail) {
        if (request == null || request.email() == null || request.email().isBlank() || request.accessLevel() == null) {
            throw bad("Cần cung cấp email người nhận và mức quyền (VIEWER / REVIEWER)");
        }
        User owner = requireUser(actorEmail);
        Job job = jobs.findByJobIdAndUserId(jobId, owner.getId())
                .orElseThrow(() -> notFound("Không tìm thấy JD thuộc tài khoản của bạn"));

        String targetEmail = request.email().strip();
        User target = users.findByEmail(targetEmail)
                .orElseThrow(() -> notFound("Không tìm thấy tài khoản " + targetEmail));
        if (target.getId() == owner.getId()) {
            throw bad("Bạn đã là chủ sở hữu của JD này");
        }
        if (target.getUserStatus() == UserStatus.LOCKED) {
            throw bad("Không thể chia sẻ cho tài khoản đang bị khoá");
        }

        JobMember member = members.findByJobIdAndUserId(jobId, target.getId())
                .orElseGet(() -> new JobMember(job, target, request.accessLevel(), owner.getEmail()));
        member.setAccessLevel(request.accessLevel());
        member.setGrantedBy(owner.getEmail());
        member.setGrantedAt(LocalDateTime.now());
        JobMember saved = members.save(member);

        adminService.audit("JOB_SHARE_GRANT", "Job", jobId, owner.getEmail(),
                "target=" + target.getEmail() + ", accessLevel=" + request.accessLevel());
        return toMemberResponse(saved);
    }

    @Transactional
    public void revokeShare(Long jobId, Long targetUserId, String actorEmail) {
        User owner = requireUser(actorEmail);
        jobs.findByJobIdAndUserId(jobId, owner.getId())
                .orElseThrow(() -> notFound("Không tìm thấy JD thuộc tài khoản của bạn"));
        JobMember member = members.findByJobIdAndUserId(jobId, targetUserId)
                .orElseThrow(() -> notFound("Người dùng chưa được chia sẻ JD này"));
        String targetEmail = member.getUser().getEmail();
        members.delete(member);
        adminService.audit("JOB_SHARE_REVOKE", "Job", jobId, owner.getEmail(),
                "target=" + targetEmail);
    }

    // ===================== Truy cập JD được chia sẻ (Row-level) =====================

    @Transactional(readOnly = true)
    public List<SharedJobSummary> listSharedWithMe(String actorEmail) {
        User current = requireUser(actorEmail);
        return members.findByUserId(current.getId()).stream()
                .map(m -> new SharedJobSummary(
                        m.getJob().getJobId(),
                        m.getJob().getTitle(),
                        m.getJob().getStatus(),
                        m.getJob().getUser().getEmail(),
                        m.getJob().getUser().getFullName(),
                        m.getAccessLevel(),
                        m.getJob().getCvs().size(),
                        m.getJob().getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public SharedJobDetail getSharedJob(Long jobId, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        Long ownerId = member.getJob().getUser().getId();
        return new SharedJobDetail(jobService.getJob(jobId, ownerId), member.getAccessLevel(),
                member.getJob().getUser().getEmail());
    }

    @Transactional(readOnly = true)
    public CvQueueResponse listCvs(Long jobId, CVStatus status, int page, int size, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        return cvQueryService.list(jobId, member.getJob().getUser().getId(), status, page, size);
    }

    @Transactional(readOnly = true)
    public CvExtractionDetail cvDetail(Long jobId, Long cvId, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        requireCvInJob(jobId, cvId);
        return cvQueryService.detail(cvId, member.getJob().getUser().getId());
    }

    @Transactional(readOnly = true)
    public CvQueryService.StoredFile cvFile(Long jobId, Long cvId, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        requireCvInJob(jobId, cvId);
        return cvQueryService.file(cvId, member.getJob().getUser().getId());
    }

    @Transactional(readOnly = true)
    public PageResponse<RankingItem> ranking(Long jobId, RankingFilter filter, Pageable pageable, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        return scoringService.getRanking(jobId, member.getJob().getUser().getId(), filter, pageable);
    }

    @Transactional(readOnly = true)
    public MatchDetailResponse matchDetail(Long jobId, Long cvId, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        requireCvInJob(jobId, cvId);
        return scoringService.getMatchDetail(cvId, member.getJob().getUser().getId());
    }

    @Transactional(readOnly = true)
    public CvReviewResponse getReview(Long jobId, Long cvId, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        requireCvInJob(jobId, cvId);
        return cvReviewService.get(cvId, member.getJob().getUser().getId());
    }

    @Transactional
    public CvReviewResponse saveReview(Long jobId, Long cvId, CvReviewRequest request, String actorEmail) {
        JobMember member = requireMember(jobId, actorEmail);
        if (member.getAccessLevel() != JobAccessLevel.REVIEWER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn chỉ có quyền VIEWER trên JD này, không thể đánh giá CV");
        }
        requireCvInJob(jobId, cvId);
        CvReviewResponse saved = cvReviewService.save(cvId, member.getJob().getUser().getId(), request);
        adminService.audit("SHARED_CV_REVIEW", "CV", cvId, actorEmail,
                "jobId=" + jobId + ", status=" + saved.reviewStatus());
        return saved;
    }

    // ===================== helpers =====================

    private User requireUser(String email) {
        if (email == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private JobMember requireMember(Long jobId, String actorEmail) {
        User current = requireUser(actorEmail);
        return members.findByJobIdAndUserId(jobId, current.getId())
                .orElseThrow(() -> notFound("Bạn không có quyền truy cập JD được chia sẻ này"));
    }

    private void requireCvInJob(Long jobId, Long cvId) {
        CVs cv = cvs.findById(cvId).orElseThrow(() -> notFound("Không tìm thấy hồ sơ"));
        if (!cv.getJob().getJobId().equals(jobId)) {
            throw notFound("Hồ sơ không thuộc JD này");
        }
    }

    private static JobMemberResponse toMemberResponse(JobMember m) {
        return new JobMemberResponse(m.getUser().getId(), m.getUser().getEmail(), m.getUser().getFullName(),
                m.getAccessLevel(), m.getGrantedBy(), m.getGrantedAt());
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
