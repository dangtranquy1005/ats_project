package ATS.rbac;

import ATS.entities.User;
import ATS.rbac.entity.Permission;
import ATS.rbac.entity.Role;
import ATS.rbac.entity.UserRole;
import ATS.rbac.repository.PermissionRepository;
import ATS.rbac.repository.RoleRepository;
import ATS.rbac.repository.UserRoleRepository;
import ATS.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Seed dữ liệu RBAC ban đầu (mục 5.2 tài liệu) — chạy mỗi lần app khởi động, an toàn khi chạy lại:
 * <ol>
 *   <li>Thêm các Permission còn thiếu trong {@link PermissionCodes#ALL}.</li>
 *   <li>Tạo cây phân cấp 3 Role mặc định (mục 6.1):
 *       {@code ADMIN -> RECRUITER -> INTERVIEWER}.
 *       Role đã tồn tại không bị ghi đè quyền tuỳ chỉnh, chỉ bổ sung các permission hệ thống mới thêm lần đầu.</li>
 *   <li>Đồng bộ người dùng cũ: user chưa có dòng nào trong tbl_user_roles được gán Role theo
 *       cột enum role cũ (null -> RECRUITER).</li>
 * </ol>
 * Tắt bằng cấu hình {@code ats.rbac.seed.enabled=false}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "ats.rbac.seed.enabled", havingValue = "true", matchIfMissing = true)
public class RbacDataSeeder implements ApplicationRunner {

    static final String SEEDER = "SYSTEM_SEED";

    private final PermissionRepository permissions;
    private final RoleRepository roles;
    private final UserRoleRepository userRoles;
    private final UserRepository users;

    public RbacDataSeeder(PermissionRepository permissions, RoleRepository roles,
                          UserRoleRepository userRoles, UserRepository users) {
        this.permissions = permissions;
        this.roles = roles;
        this.userRoles = userRoles;
        this.users = users;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Set<String> newlyAdded = seedPermissions();
        boolean interviewerCreated = roles.findByName(PermissionCodes.ROLE_INTERVIEWER).isEmpty();

        Role interviewer = ensureRole(PermissionCodes.ROLE_INTERVIEWER,
                "Hội đồng phỏng vấn / Người xem: chỉ xem JD được chia sẻ, CV và bảng xếp hạng",
                null, PermissionCodes.INTERVIEWER_DEFAULTS);
        Role recruiter = ensureRole(PermissionCodes.ROLE_RECRUITER,
                "Nhà tuyển dụng: kế thừa INTERVIEWER + tạo/sửa JD, tải/đánh giá CV, chấm điểm",
                interviewer, PermissionCodes.RECRUITER_DEFAULTS);
        Role admin = ensureRole(PermissionCodes.ROLE_ADMIN,
                "Quản trị hệ thống: kế thừa RECRUITER + quản lý từ điển, người dùng, nhật ký và phân quyền",
                recruiter, PermissionCodes.ADMIN_DEFAULTS);

        if (interviewerCreated && recruiter.getParent() == null) {
            recruiter.setParent(interviewer);
        }
        grantNewlyAddedDefault(recruiter, PermissionCodes.RECRUITER_DEFAULTS, newlyAdded);
        grantNewlyAddedDefault(admin, PermissionCodes.ADMIN_DEFAULTS, newlyAdded);
        // Chống tự khoá: ADMIN luôn giữ quyền quản trị phân quyền.
        permissions.findByCode(PermissionCodes.RBAC_MANAGE).ifPresent(p -> admin.getPermissions().add(p));

        syncLegacyUsers(admin, recruiter);
    }

    private Set<String> seedPermissions() {
        Set<String> created = new HashSet<>();
        for (Map.Entry<String, String> e : PermissionCodes.ALL.entrySet()) {
            if (!permissions.existsByCode(e.getKey())) {
                permissions.save(new Permission(e.getKey(), e.getValue()));
                created.add(e.getKey());
            }
        }
        return created;
    }

    private Role ensureRole(String name, String description, Role parent, List<String> defaults) {
        return roles.findByName(name).orElseGet(() -> {
            Role role = new Role(name, description, true);
            role.setParent(parent);
            role.setPermissions(new HashSet<>(permissions.findByCodeIn(defaults)));
            log.info("RBAC: tạo Role {} với {} quyền mặc định", name, role.getPermissions().size());
            return roles.save(role);
        });
    }

    private void grantNewlyAddedDefault(Role role, List<String> defaults, Set<String> newlyAdded) {
        List<String> toGrant = defaults.stream().filter(newlyAdded::contains).toList();
        if (!toGrant.isEmpty()) {
            role.getPermissions().addAll(permissions.findByCodeIn(toGrant));
        }
    }

    private void syncLegacyUsers(Role admin, Role recruiter) {
        int synced = 0;
        for (User user : users.findAll()) {
            if (userRoles.existsByUserId(user.getId())) continue;
            Role role = user.getRole() == ATS.enums.Role.ADMIN ? admin : recruiter;
            userRoles.save(new UserRole(user, role, SEEDER));
            synced++;
        }
        if (synced > 0) log.info("RBAC: đã gán Role cho {} người dùng cũ", synced);
    }
}
