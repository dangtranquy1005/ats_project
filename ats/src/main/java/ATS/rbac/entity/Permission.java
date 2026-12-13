package ATS.rbac.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Quyền hạn (Permission) — một hành động cụ thể trên một tài nguyên.
 * Đặt tên theo quy ước "tainguyen.hanhdong" (VD: jobs.create, cvs.review) — mục 3.3 tài liệu RBAC.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tbl_permissions")
public class Permission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String code;

    @Column(length = 200)
    private String description;

    public Permission(String code, String description) {
        this.code = code;
        this.description = description;
    }
}
