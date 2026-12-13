package ATS.rbac;

import java.lang.annotation.*;

/**
 * Khai báo Permission cần có để gọi một endpoint — tương đương {@code [Authorize(Policy = "grades.edit")]}
 * trong tài liệu (mục 4.3.2 / 5.3). Đặt trên method hoặc class của Controller.
 * <pre>
 * &#64;RequirePermission(PermissionCodes.RBAC_MANAGE)
 * &#64;GetMapping("/roles")
 * public List&lt;RoleResponse&gt; roles() { ... }
 * </pre>
 * Được kiểm tra bởi {@link PermissionInterceptor} dựa trên dữ liệu trong DB.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequirePermission {
    String value();
}
