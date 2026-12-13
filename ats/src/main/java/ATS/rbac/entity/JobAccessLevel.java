package ATS.rbac.entity;

/**
 * Vai trò theo ngữ cảnh trên từng tin tuyển dụng (Context-scoped Role — mục 6.3.1).
 * <ul>
 *   <li>{@code VIEWER}: chỉ được xem JD, danh sách/chi tiết CV, file PDF và bảng xếp hạng của JD được chia sẻ.</li>
 *   <li>{@code REVIEWER}: ngoài quyền xem, được phép đánh giá HR (Shortlist/Reject/ghi chú)
 *       nếu Role hệ thống của user cũng có Permission {@code cvs.review}.</li>
 * </ul>
 */
public enum JobAccessLevel {
    VIEWER,
    REVIEWER
}
