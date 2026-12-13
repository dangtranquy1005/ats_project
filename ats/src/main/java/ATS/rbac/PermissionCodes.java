package ATS.rbac;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Danh mục Permission của hệ thống ATS, đặt tên theo quy ước "tainguyen.hanhdong".
 * Sau khi seed ban đầu, Admin có thể thêm/bớt quyền cho Role trong DB qua /api/v1/rbac
 * mà không cần sửa code (Dynamic Permission — mục 6.2).
 */
public final class PermissionCodes {
    private PermissionCodes() {}

    // ---- Tin tuyển dụng (Job Description) ----
    public static final String JOBS_VIEW = "jobs.view";
    public static final String JOBS_CREATE = "jobs.create";
    public static final String JOBS_EDIT = "jobs.edit";
    public static final String JOBS_DELETE = "jobs.delete";
    public static final String JOBS_IMPORT = "jobs.import";
    public static final String JOBS_SHARE = "jobs.share";

    // ---- Hồ sơ ứng viên (CV) ----
    public static final String CVS_VIEW = "cvs.view";
    public static final String CVS_UPLOAD = "cvs.upload";
    public static final String CVS_REVIEW = "cvs.review";
    public static final String CVS_DELETE = "cvs.delete";
    public static final String CVS_EXTRACT_TEST = "cvs.extract_test";

    // ---- Chấm điểm & xếp hạng ----
    public static final String SCORING_RUN = "scoring.run";
    public static final String RANKING_VIEW = "ranking.view";
    public static final String RANKING_EXPORT = "ranking.export";

    // ---- Từ điển kỹ năng ----
    public static final String SKILLS_VIEW = "skills.view";
    public static final String SKILLS_MANAGE = "skills.manage";
    public static final String UNKNOWN_SKILLS_VIEW = "unknown_skills.view";

    // ---- Quản trị người dùng, nhật ký & phân quyền ----
    public static final String USERS_MANAGE = "users.manage";
    public static final String AUDIT_VIEW = "audit.view";
    public static final String RBAC_MANAGE = "rbac.manage";

    /**
     * 3 vai trò mặc định theo mô hình phân cấp (Hierarchical RBAC — mục 6.1):
     * ADMIN -> kế thừa RECRUITER -> kế thừa INTERVIEWER.
     */
    public static final String ROLE_INTERVIEWER = "INTERVIEWER";
    public static final String ROLE_RECRUITER = "RECRUITER";
    public static final String ROLE_ADMIN = "ADMIN";

    /** code -> mô tả, dùng để seed bảng tbl_permissions. */
    public static final Map<String, String> ALL;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(JOBS_VIEW, "Xem danh sách / chi tiết tin tuyển dụng (kể cả JD được chia sẻ)");
        m.put(JOBS_CREATE, "Tạo tin tuyển dụng");
        m.put(JOBS_EDIT, "Sửa tin tuyển dụng, kỹ năng yêu cầu, cấu hình chấm điểm");
        m.put(JOBS_DELETE, "Xoá tin tuyển dụng");
        m.put(JOBS_IMPORT, "Nhập tin tuyển dụng từ file PDF");
        m.put(JOBS_SHARE, "Chia sẻ / thu hồi quyền xem hoặc đánh giá JD cho thành viên khác");
        m.put(CVS_VIEW, "Xem CV, trạng thái xử lý, file PDF gốc");
        m.put(CVS_UPLOAD, "Tải CV lên và chạy lại xử lý CV lỗi");
        m.put(CVS_REVIEW, "Duyệt / hiệu chỉnh kết quả trích xuất và ghi chú HR cho CV");
        m.put(CVS_DELETE, "Xoá CV");
        m.put(CVS_EXTRACT_TEST, "Thử trích xuất văn bản từ PDF");
        m.put(SCORING_RUN, "Chạy chấm điểm lại cho một tin tuyển dụng");
        m.put(RANKING_VIEW, "Xem bảng xếp hạng và chi tiết điểm khớp");
        m.put(RANKING_EXPORT, "Xuất bảng xếp hạng ra CSV");
        m.put(SKILLS_VIEW, "Tra cứu từ điển kỹ năng");
        m.put(SKILLS_MANAGE, "Thêm / sửa / xoá kỹ năng, alias, nhóm kỹ năng");
        m.put(UNKNOWN_SKILLS_VIEW, "Xem các kỹ năng chưa có trong từ điển");
        m.put(USERS_MANAGE, "Xem danh sách người dùng và khoá / mở khoá tài khoản");
        m.put(AUDIT_VIEW, "Xem nhật ký kiểm tra (audit log) về phân quyền và chia sẻ");
        m.put(RBAC_MANAGE, "Quản trị Role, Permission và gán Role cho người dùng");
        ALL = Map.copyOf(m);
    }

    /** Quyền mặc định của INTERVIEWER (Least Privilege: chỉ xem JD được chia sẻ, CV và xếp hạng). */
    public static final List<String> INTERVIEWER_DEFAULTS = List.of(
            JOBS_VIEW, CVS_VIEW, RANKING_VIEW, SKILLS_VIEW);

    /** Quyền RIÊNG của RECRUITER — RECRUITER còn kế thừa toàn bộ quyền của INTERVIEWER. */
    public static final List<String> RECRUITER_DEFAULTS = List.of(
            JOBS_CREATE, JOBS_EDIT, JOBS_DELETE, JOBS_IMPORT, JOBS_SHARE,
            CVS_UPLOAD, CVS_REVIEW, CVS_DELETE, CVS_EXTRACT_TEST,
            SCORING_RUN, RANKING_EXPORT);

    /** Quyền RIÊNG của ADMIN — ADMIN còn kế thừa toàn bộ quyền của RECRUITER (và INTERVIEWER). */
    public static final List<String> ADMIN_DEFAULTS = List.of(
            SKILLS_MANAGE, UNKNOWN_SKILLS_VIEW, USERS_MANAGE, AUDIT_VIEW, RBAC_MANAGE);
}
