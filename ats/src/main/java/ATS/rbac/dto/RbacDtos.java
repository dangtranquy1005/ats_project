package ATS.rbac.dto;

import ATS.enums.UserStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Các DTO request/response của API quản trị phân quyền /api/v1/rbac. */
public final class RbacDtos {
    private RbacDtos() {}

    public record PermissionResponse(Long id, String code, String description) {}

    public record PermissionRequest(String code, String description) {}

    /**
     * @param permissions          quyền gán TRỰC TIẾP cho Role
     * @param effectivePermissions quyền hiệu lực (gồm cả quyền kế thừa từ Role cha)
     */
    public record RoleResponse(Long id, String name, String description, String parentRole, boolean systemRole,
                               Set<String> permissions, Set<String> effectivePermissions) {}

    /** Tạo/sửa Role. {@code permissionCodes} là danh sách quyền gán trực tiếp (thay thế toàn bộ khi sửa). */
    public record RoleRequest(String name, String description, String parentRole, List<String> permissionCodes) {}

    public record AssignRoleRequest(String roleName) {}

    public record UpdateUserStatusRequest(UserStatus status) {}

    public record UserRolesResponse(Long userId, String email, String fullName, UserStatus userStatus,
                                    List<String> assignedRoles, Set<String> effectiveRoles,
                                    Set<String> permissions) {}

    public record AuditLogResponse(Long auditLogId, String action, String entityType, Long entityId,
                                   String performedBy, String changes, LocalDateTime timestamp,
                                   String ipAddress) {}
}
