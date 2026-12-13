package ATS.rbac;

import ATS.entities.User;
import ATS.rbac.entity.Permission;
import ATS.rbac.entity.Role;
import ATS.rbac.entity.UserRole;
import ATS.rbac.repository.RoleRepository;
import ATS.rbac.repository.UserRoleRepository;
import ATS.repository.UserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Kiểm tra Permission ĐỘNG từ Database (tương đương IPermissionService ở mục 4.4 tài liệu).
 * <p>
 * Luồng: User -> UserRole -> Role (+ toàn bộ Role cha, mục 6.1) -> RolePermission -> Permission.
 * Vì đọc trực tiếp từ DB ở mỗi request nên khi Admin thêm/bớt quyền của một Role,
 * thay đổi có hiệu lực ngay — không cần sửa code, build lại hay đăng nhập lại.
 * <p>
 * Bean tên "rbac" để code mới có thể dùng trong SpEL: {@code @PreAuthorize("@rbac.has('jobs.create')")}.
 */
@Service("rbac")
public class PermissionService {

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;

    public PermissionService(UserRepository userRepository, UserRoleRepository userRoleRepository,
                             RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
    }

    /** User (theo email đăng nhập) có Permission {@code code} hay không. */
    @Transactional(readOnly = true)
    public boolean userHasPermission(String email, String code) {
        if (email == null || code == null) return false;
        return getEffectivePermissions(email).contains(code);
    }

    /** Dùng trong SpEL: kiểm tra quyền của user đang đăng nhập. */
    @Transactional(readOnly = true)
    public boolean has(String code) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return false;
        return userHasPermission(auth.getName(), code);
    }

    /** Role được gán TRỰC TIẾP cho user (chưa tính kế thừa). */
    @Transactional(readOnly = true)
    public List<Role> getAssignedRoles(String email) {
        List<Role> roles = userRoleRepository.findByUserEmail(email).stream().map(UserRole::getRole).toList();
        if (!roles.isEmpty()) return roles;
        // Cầu nối với dữ liệu cũ: user chưa có dòng nào trong tbl_user_roles (VD: vừa đăng ký sau khi
        // app khởi động) thì dùng Role tương ứng với cột enum role cũ trong tbl_users.
        return userRepository.findByEmail(email)
                .flatMap(this::legacyRole)
                .map(List::of)
                .orElse(List.of());
    }

    /** Role hiệu lực = Role được gán + toàn bộ Role cha mà chúng kế thừa (Hierarchical RBAC). */
    @Transactional(readOnly = true)
    public Set<String> getEffectiveRoleNames(String email) {
        Set<String> names = new LinkedHashSet<>();
        for (Role role : expandHierarchy(getAssignedRoles(email))) names.add(role.getName());
        return names;
    }

    /** Tập Permission hiệu lực của user. */
    @Transactional(readOnly = true)
    public Set<String> getEffectivePermissions(String email) {
        Set<String> codes = new TreeSet<>();
        for (Role role : expandHierarchy(getAssignedRoles(email))) {
            for (Permission p : role.getPermissions()) codes.add(p.getCode());
        }
        return codes;
    }

    /** Duyệt Role và chuỗi Role cha; có tập visited để không lặp vô hạn nếu dữ liệu bị vòng. */
    static List<Role> expandHierarchy(Collection<Role> assigned) {
        List<Role> result = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (Role role : assigned) {
            Role current = role;
            while (current != null && visited.add(current.getId())) {
                result.add(current);
                current = current.getParent();
            }
        }
        return result;
    }

    private Optional<Role> legacyRole(User user) {
        String name = user.getRole() == null ? PermissionCodes.ROLE_RECRUITER : user.getRole().name();
        return roleRepository.findByName(name);
    }
}
