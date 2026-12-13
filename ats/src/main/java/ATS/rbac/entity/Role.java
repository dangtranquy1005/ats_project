package ATS.rbac.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

/**
 * Vai trò (Role) — tập hợp các Permission.
 * <ul>
 *   <li>Quan hệ Role - Permission là nhiều-nhiều, lưu ở bảng trung gian tbl_role_permissions (mục 3.1).</li>
 *   <li>{@code parent}: Role cha mà Role này KẾ THỪA toàn bộ quyền (Hierarchical RBAC — mục 6.1).
 *       VD: ADMIN kế thừa RECRUITER.</li>
 *   <li>{@code systemRole}: Role mặc định của hệ thống (ADMIN, RECRUITER) — không cho xoá.</li>
 * </ul>
 * Lưu ý: khác với enum {@code ATS.enums.Role} (cột role cũ trong tbl_users), đây là bảng Role động.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tbl_roles")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    @Column(length = 200)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_role_id")
    private Role parent;

    @Column(name = "system_role", nullable = false)
    private boolean systemRole;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "tbl_role_permissions",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    public Role(String name, String description, boolean systemRole) {
        this.name = name;
        this.description = description;
        this.systemRole = systemRole;
    }
}
