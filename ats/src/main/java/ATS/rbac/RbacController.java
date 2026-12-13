package ATS.rbac;

import ATS.dto.PageResponse;
import ATS.rbac.dto.RbacDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * API quản trị phân quyền RBAC, quản lý trạng thái người dùng và nhật ký kiểm tra (Audit Log).
 * Mọi endpoint dùng @RequirePermission dựa trên dữ liệu động từ DB.
 */
@RestController
@RequestMapping("/api/v1/rbac")
@RequirePermission(PermissionCodes.RBAC_MANAGE)
@Tag(name = "RBAC", description = "Phân quyền theo vai trò: Role, Permission, gán Role, khoá tài khoản, Audit Log")
public class RbacController {

    private final RbacAdminService service;
    private final EndpointPermissionRegistry registry;

    public RbacController(RbacAdminService service, EndpointPermissionRegistry registry) {
        this.service = service;
        this.registry = registry;
    }

    private static String actor(Authentication auth) {
        if (auth == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return auth.getName();
    }

    @Operation(summary = "Danh sách Permission trong hệ thống")
    @GetMapping("/permissions")
    public List<PermissionResponse> permissions() {
        return service.listPermissions();
    }

    @Operation(summary = "Tạo Permission mới (dạng tainguyen.hanhdong)")
    @PostMapping("/permissions")
    @ResponseStatus(HttpStatus.CREATED)
    public PermissionResponse createPermission(@RequestBody PermissionRequest request, Authentication auth) {
        return service.createPermission(request, actor(auth));
    }

    @Operation(summary = "Danh sách Role kèm quyền trực tiếp và quyền hiệu lực (gồm kế thừa)")
    @GetMapping("/roles")
    public List<RoleResponse> roles() {
        return service.listRoles();
    }

    @Operation(summary = "Tạo Role mới")
    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public RoleResponse createRole(@RequestBody RoleRequest request, Authentication auth) {
        return service.createRole(request, actor(auth));
    }

    @Operation(summary = "Sửa mô tả / Role cha / danh sách quyền của Role (permissionCodes thay thế toàn bộ)")
    @PutMapping("/roles/{id}")
    public RoleResponse updateRole(@PathVariable Long id, @RequestBody RoleRequest request, Authentication auth) {
        return service.updateRole(id, request, actor(auth));
    }

    @Operation(summary = "Xoá Role (không áp dụng cho Role hệ thống hoặc Role đang được gán)")
    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRole(@PathVariable Long id, Authentication auth) {
        service.deleteRole(id, actor(auth));
    }

    @Operation(summary = "Danh sách người dùng kèm trạng thái, Role và quyền hiệu lực")
    @RequirePermission(PermissionCodes.USERS_MANAGE)
    @GetMapping("/users")
    public List<UserRolesResponse> users() {
        return service.listUsers();
    }

    @Operation(summary = "Role và quyền của một người dùng")
    @RequirePermission(PermissionCodes.USERS_MANAGE)
    @GetMapping("/users/{userId}/roles")
    public UserRolesResponse userRoles(@PathVariable Long userId) {
        return service.getUser(userId);
    }

    @Operation(summary = "Gán Role cho người dùng")
    @PostMapping("/users/{userId}/roles")
    public UserRolesResponse assign(@PathVariable Long userId, @RequestBody AssignRoleRequest request,
                                    Authentication auth) {
        return service.assignRole(userId, request, actor(auth));
    }

    @Operation(summary = "Thu hồi Role của người dùng")
    @DeleteMapping("/users/{userId}/roles/{roleName}")
    public UserRolesResponse revoke(@PathVariable Long userId, @PathVariable String roleName, Authentication auth) {
        return service.revokeRole(userId, roleName, actor(auth));
    }

    @Operation(summary = "Khoá hoặc mở khoá tài khoản người dùng (ACTIVE / LOCKED)")
    @RequirePermission(PermissionCodes.USERS_MANAGE)
    @PatchMapping("/users/{userId}/status")
    public UserRolesResponse updateStatus(@PathVariable Long userId, @RequestBody UpdateUserStatusRequest request,
                                          Authentication auth) {
        return service.updateUserStatus(userId, request, actor(auth));
    }

    @Operation(summary = "Xem nhật ký kiểm tra (Audit Log) cho phân quyền và chia sẻ JD")
    @RequirePermission(PermissionCodes.AUDIT_VIEW)
    @GetMapping("/audit-logs")
    public PageResponse<AuditLogResponse> auditLogs(@RequestParam(required = false) String action,
                                                    @RequestParam(required = false) String entityType,
                                                    @RequestParam(required = false) String performedBy,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return service.listAuditLogs(action, entityType, performedBy, page, size);
    }

    @Operation(summary = "Bảng ánh xạ endpoint -> Permission đang áp dụng cho các API nghiệp vụ")
    @GetMapping("/endpoints")
    public Map<String, String> endpoints() {
        return registry.all();
    }
}
