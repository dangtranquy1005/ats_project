package ATS.enums;

/** Quyền chi tiết dùng cho kiểm tra RBAC ở tầng API và giao diện. */
public enum Permission {
    USER_READ,
    USER_MANAGE,
    SKILL_READ,
    SKILL_MANAGE,
    JOB_READ,
    JOB_WRITE,
    CV_READ,
    CV_UPLOAD,
    CV_DELETE,
    CV_REVIEW,
    SCORING_RUN,
    SCORING_EXPORT
}
