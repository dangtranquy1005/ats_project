package ATS.dto;

import ATS.enums.Role;
import ATS.enums.UserStatus;

import java.util.Set;

/** Thông tin phiên đăng nhập kèm quyền RBAC; không trả mật khẩu hoặc password hash. */
public record UserProfileResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        UserStatus userStatus,
        Set<String> permissions
) {
    public UserProfileResponse(Long id, String fullName, String email, Role role) {
        this(
                id,
                fullName,
                email,
                role,
                UserStatus.ACTIVE,
                role == null ? Set.of() : role.getPermissionNames()
        );
    }
}
