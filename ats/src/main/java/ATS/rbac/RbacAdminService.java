package ATS.rbac;

import ATS.dto.PageResponse;
import ATS.entities.AuditLog;
import ATS.entities.User;
import ATS.enums.UserStatus;
import ATS.rbac.dto.RbacDtos.*;
import ATS.rbac.entity.Permission;
import ATS.rbac.entity.Role;
import ATS.rbac.entity.UserRole;
import ATS.rbac.repository.PermissionRepository;
import ATS.rbac.repository.RoleRepository;
import ATS.rbac.repository.UserRoleRepository;
import ATS.repository.AuditLogRepository;
import ATS.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Nghiệp vụ quản trị RBAC: tạo Role/Permission, gán quyền cho Role, gán Role cho User,
 * khoá/mở khoá tài khoản và xem nhật ký kiểm tra (Audit Log).
 * Mọi thay đổi quyền hoặc trạng thái tài khoản đều được ghi vào tbl_audit_log (mục 7.1).
 */
@Service
public class RbacAdminService {

    private static final Pattern ROLE_NAME = Pattern.compile("^[A-Z][A-Z0-9_]{1,49}$");
    private static final Pattern PERMISSION_CODE = Pattern.compile("^[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*$");

    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final UserRoleRepository userRoles;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final PermissionService permissionService;

    public RbacAdminService(RoleRepository roles, PermissionRepository permissions, UserRoleRepository userRoles,
                            UserRepository users, AuditLogRepository auditLogs, PermissionService permissionService) {
        this.roles = roles;
        this.permissions = permissions;
        this.userRoles = userRoles;
        this.users = users;
        this.auditLogs = auditLogs;
        this.permissionService = permissionService;
    }

    // ===================== Permission =====================

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions() {
        return permissions.findAll().stream()
                .sorted(Comparator.comparing(Permission::getCode))
                .map(p -> new PermissionResponse(p.getId(), p.getCode(), p.getDescription()))
                .toList();
    }

    @Transactional
    public PermissionResponse createPermission(PermissionRequest request, String actor) {
        String code = request == null || request.code() == null ? "" : request.code().strip();
        if (!PERMISSION_CODE.matcher(code).matches()) {
            throw bad("Mã quyền phải theo dạng 'tainguyen.hanhdong', chữ thường (VD: reports.view)");
        }
        if (permissions.existsByCode(code)) throw bad("Quyền " + code + " đã tồn tại");
        Permission saved = permissions.save(new Permission(code, request.description()));
        audit("PERMISSION_CREATE", "Permission", saved.getId(), actor, "code=" + code);
        return new PermissionResponse(saved.getId(), saved.getCode(), saved.getDescription());
    }

    // ===================== Role =====================

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles() {
        return roles.findAll().stream().sorted(Comparator.comparing(Role::getId)).map(this::toResponse).toList();
    }

    @Transactional
    public RoleResponse createRole(RoleRequest request, String actor) {
        if (request == null) throw bad("Thiếu dữ liệu Role");
        String name = request.name() == null ? "" : request.name().strip().toUpperCase();
        if (!ROLE_NAME.matcher(name).matches()) {
            throw bad("Tên Role chỉ gồm chữ IN HOA, số, dấu gạch dưới (2-50 ký tự), VD: HR_MANAGER");
        }
        if (roles.existsByName(name)) throw bad("Role " + name + " đã tồn tại");

        Role role = new Role(name, request.description(), false);
        role.setParent(resolveParent(request.parentRole(), null));
        role.setPermissions(resolvePermissions(request.permissionCodes()));
        Role saved = roles.save(role);
        audit("ROLE_CREATE", "Role", saved.getId(), actor, describe(saved));
        return toResponse(saved);
    }

    @Transactional
    public RoleResponse updateRole(Long id, RoleRequest request, String actor) {
        if (request == null) throw bad("Thiếu dữ liệu Role");
        Role role = roles.findById(id).orElseThrow(() -> notFound("Không tìm thấy Role"));
        String before = describe(role);

        if (request.description() != null) role.setDescription(request.description());
        role.setParent(resolveParent(request.parentRole(), role));
        if (request.permissionCodes() != null) {
            Set<Permission> next = resolvePermissions(request.permissionCodes());
            // Chống tự khoá hệ thống: không được gỡ quyền quản trị phân quyền khỏi ADMIN.
            if (PermissionCodes.ROLE_ADMIN.equals(role.getName())
                    && next.stream().noneMatch(p -> PermissionCodes.RBAC_MANAGE.equals(p.getCode()))) {
                throw bad("Không thể gỡ quyền " + PermissionCodes.RBAC_MANAGE + " khỏi Role ADMIN");
            }
            role.setPermissions(next);
        }
        Role saved = roles.save(role);
        audit("ROLE_UPDATE", "Role", saved.getId(), actor, "before{" + before + "} after{" + describe(saved) + "}");
        return toResponse(saved);
    }

    @Transactional
    public void deleteRole(Long id, String actor) {
        Role role = roles.findById(id).orElseThrow(() -> notFound("Không tìm thấy Role"));
        if (role.isSystemRole()) throw bad("Không thể xoá Role hệ thống " + role.getName());
        if (userRoles.existsByRoleId(id)) throw bad("Role đang được gán cho người dùng, hãy thu hồi trước khi xoá");
        if (roles.existsByParentId(id)) throw bad("Role đang là Role cha của Role khác");
        roles.delete(role);
        audit("ROLE_DELETE", "Role", id, actor, "name=" + role.getName());
    }

    // ===================== User - Role & Trạng thái tài khoản =====================

    @Transactional(readOnly = true)
    public List<UserRolesResponse> listUsers() {
        return users.findAll().stream().sorted(Comparator.comparing(User::getId)).map(this::toUserResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserRolesResponse getUser(Long userId) {
        return toUserResponse(findUser(userId));
    }

    @Transactional(readOnly = true)
    public UserRolesResponse me(String email) {
        User user = users.findByEmail(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return toUserResponse(user);
    }

    @Transactional
    public UserRolesResponse assignRole(Long userId, AssignRoleRequest request, String actor) {
        User user = findUser(userId);
        Role role = findRoleByName(request == null ? null : request.roleName());
        materializeLegacyRole(user, actor);
        if (userRoles.findByUserIdAndRoleId(user.getId(), role.getId()).isPresent()) {
            throw bad("Người dùng đã có Role " + role.getName());
        }
        userRoles.save(new UserRole(user, role, actor));
        userRoles.flush();
        syncLegacyEnum(user);
        audit("USER_ROLE_ASSIGN", "User", user.getId(), actor, "email=" + user.getEmail() + ", role=" + role.getName());
        return toUserResponse(user);
    }

    @Transactional
    public UserRolesResponse revokeRole(Long userId, String roleName, String actor) {
        User user = findUser(userId);
        Role role = findRoleByName(roleName);
        materializeLegacyRole(user, actor);
        UserRole link = userRoles.findByUserIdAndRoleId(user.getId(), role.getId())
                .orElseThrow(() -> notFound("Người dùng không có Role " + role.getName()));
        if (userRoles.findByUserId(user.getId()).size() <= 1) {
            throw bad("Mỗi người dùng phải có ít nhất 1 Role. Hãy gán Role khác trước khi thu hồi");
        }
        if (user.getEmail().equalsIgnoreCase(actor) && PermissionCodes.ROLE_ADMIN.equals(role.getName())) {
            throw bad("Không thể tự thu hồi Role ADMIN của chính mình");
        }
        userRoles.delete(link);
        userRoles.flush();
        syncLegacyEnum(user);
        audit("USER_ROLE_REVOKE", "User", user.getId(), actor, "email=" + user.getEmail() + ", role=" + role.getName());
        return toUserResponse(user);
    }

    @Transactional
    public UserRolesResponse updateUserStatus(Long userId, UpdateUserStatusRequest request, String actor) {
        if (request == null || request.status() == null) throw bad("Thiếu trạng thái tài khoản (ACTIVE / LOCKED)");
        User user = findUser(userId);
        if (user.getEmail().equalsIgnoreCase(actor) && request.status() == UserStatus.LOCKED) {
            throw bad("Không thể tự khoá tài khoản của chính mình");
        }
        UserStatus before = effectiveStatus(user);
        user.setUserStatus(request.status());
        users.save(user);
        audit("USER_STATUS_UPDATE", "User", user.getId(), actor,
                "email=" + user.getEmail() + ", status=" + before + " -> " + request.status());
        return toUserResponse(user);
    }

    // ===================== Nhật ký kiểm tra (Audit Log) =====================

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAuditLogs(String action, String entityType, String performedBy,
                                                        int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw bad("page >= 0, size trong [1, 100]");
        }
        String fAction = blankToNull(action);
        String fEntity = blankToNull(entityType);
        String fActor = blankToNull(performedBy);

        if (fAction == null && fEntity == null && fActor == null) {
            Page<AuditLog> paged = auditLogs.findAll(
                    PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "timestamp", "auditLogId")));
            return toPage(paged.getContent(), page, size, paged.getTotalElements(), paged.getTotalPages());
        }

        List<AuditLog> filtered = auditLogs.findAll(Sort.by(Sort.Direction.DESC, "timestamp", "auditLogId")).stream()
                .filter(a -> fAction == null || fAction.equalsIgnoreCase(a.getAction()))
                .filter(a -> fEntity == null || fEntity.equalsIgnoreCase(a.getEntityType()))
                .filter(a -> fActor == null || (a.getPerformedBy() != null
                        && a.getPerformedBy().toLowerCase(Locale.ROOT).contains(fActor.toLowerCase(Locale.ROOT))))
                .toList();
        int from = Math.min(page * size, filtered.size());
        int to = Math.min(from + size, filtered.size());
        int totalPages = filtered.isEmpty() ? 0 : (int) Math.ceil((double) filtered.size() / size);
        return toPage(filtered.subList(from, to), page, size, filtered.size(), totalPages);
    }

    // ===================== helpers =====================

    /** User chưa có dòng nào trong tbl_user_roles (đang dùng Role cũ) -> ghi Role cũ ra bảng trước khi sửa. */
    private void materializeLegacyRole(User user, String actor) {
        if (userRoles.existsByUserId(user.getId())) return;
        String legacy = user.getRole() == null ? PermissionCodes.ROLE_RECRUITER : user.getRole().name();
        roles.findByName(legacy).ifPresent(r -> userRoles.save(new UserRole(user, r, actor)));
    }

    /**
     * Giữ cột enum role cũ trong tbl_users khớp với RBAC (frontend và các @PreAuthorize cũ đang đọc cột này):
     * có Role hiệu lực ADMIN (trực tiếp hoặc kế thừa) -> ADMIN, ngược lại -> RECRUITER.
     */
    private void syncLegacyEnum(User user) {
        boolean isAdmin = permissionService.getEffectiveRoleNames(user.getEmail()).contains(PermissionCodes.ROLE_ADMIN);
        ATS.enums.Role legacy = isAdmin ? ATS.enums.Role.ADMIN : ATS.enums.Role.RECRUITER;
        if (user.getRole() != legacy) {
            user.setRole(legacy);
            users.save(user);
        }
    }

    private Role resolveParent(String parentName, Role self) {
        if (parentName == null || parentName.isBlank()) return null;
        Role parent = findRoleByName(parentName);
        if (self != null) {
            for (Role cur = parent; cur != null; cur = cur.getParent()) {
                if (Objects.equals(cur.getId(), self.getId())) throw bad("Kế thừa Role bị vòng lặp");
            }
        }
        return parent;
    }

    private Set<Permission> resolvePermissions(List<String> codes) {
        if (codes == null || codes.isEmpty()) return new HashSet<>();
        Set<String> wanted = new HashSet<>();
        for (String c : codes) if (c != null && !c.isBlank()) wanted.add(c.strip());
        List<Permission> found = permissions.findByCodeIn(wanted);
        if (found.size() != wanted.size()) {
            Set<String> missing = new TreeSet<>(wanted);
            found.forEach(p -> missing.remove(p.getCode()));
            throw bad("Quyền không tồn tại: " + String.join(", ", missing));
        }
        return new HashSet<>(found);
    }

    private User findUser(Long userId) {
        return users.findById(userId).orElseThrow(() -> notFound("Không tìm thấy người dùng"));
    }

    private Role findRoleByName(String name) {
        if (name == null || name.isBlank()) throw bad("Thiếu tên Role");
        return roles.findByName(name.strip().toUpperCase()).orElseThrow(() -> notFound("Không tìm thấy Role " + name));
    }

    private RoleResponse toResponse(Role role) {
        Set<String> direct = new TreeSet<>();
        role.getPermissions().forEach(p -> direct.add(p.getCode()));
        Set<String> effective = new TreeSet<>();
        PermissionService.expandHierarchy(List.of(role))
                .forEach(r -> r.getPermissions().forEach(p -> effective.add(p.getCode())));
        return new RoleResponse(role.getId(), role.getName(), role.getDescription(),
                role.getParent() == null ? null : role.getParent().getName(),
                role.isSystemRole(), direct, effective);
    }

    private UserRolesResponse toUserResponse(User user) {
        List<String> assigned = permissionService.getAssignedRoles(user.getEmail()).stream().map(Role::getName).toList();
        return new UserRolesResponse(user.getId(), user.getEmail(), user.getFullName(), effectiveStatus(user),
                assigned, permissionService.getEffectiveRoleNames(user.getEmail()),
                permissionService.getEffectivePermissions(user.getEmail()));
    }

    private static UserStatus effectiveStatus(User user) {
        return user.getUserStatus() == UserStatus.LOCKED ? UserStatus.LOCKED : UserStatus.ACTIVE;
    }

    private static PageResponse<AuditLogResponse> toPage(List<AuditLog> items, int page, int size,
                                                         long totalElements, int totalPages) {
        List<AuditLogResponse> content = items.stream()
                .map(a -> new AuditLogResponse(a.getAuditLogId(), a.getAction(), a.getEntityType(),
                        a.getEntityId(), a.getPerformedBy(), a.getChanges(), a.getTimestamp(), a.getIpAddress()))
                .toList();
        return PageResponse.<AuditLogResponse>builder()
                .content(content)
                .pageNumber(page)
                .pageSize(size)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .isFirst(page == 0)
                .isLast(totalPages == 0 || page + 1 >= totalPages)
                .build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String describe(Role role) {
        Set<String> codes = new TreeSet<>();
        role.getPermissions().forEach(p -> codes.add(p.getCode()));
        return "name=" + role.getName() + ", parent=" + (role.getParent() == null ? "-" : role.getParent().getName())
                + ", permissions=" + codes;
    }

    public void audit(String action, String entityType, Long entityId, String actor, String changes) {
        AuditLog log = new AuditLog();
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setPerformedBy(actor == null ? "unknown" : actor);
        log.setChanges(changes);
        log.setTimestamp(java.time.LocalDateTime.now());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String ip = attrs.getRequest().getRemoteAddr();
            log.setIpAddress(ip != null && ip.length() > 45 ? ip.substring(0, 45) : ip);
        }
        auditLogs.save(log);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
