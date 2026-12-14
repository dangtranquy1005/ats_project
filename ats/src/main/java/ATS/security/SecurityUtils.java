package ATS.security;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

public final class SecurityUtils {
    private SecurityUtils() {}

    public static User requireUser(Authentication authentication, UserService userService) {
        if (authentication == null || authentication.getName() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        User user = userService.findByEmail(authentication.getName());
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * RECRUITER chỉ xem/thao tác trên JD và CV của chính mình.
     * HIRING_MANAGER và ADMIN được phép đọc và đánh giá dữ liệu tuyển dụng toàn hệ thống.
     */
    public static Long scopedReadUserId(User user) {
        Role role = user.getRole() == null ? Role.RECRUITER : user.getRole();
        return (role == Role.HIRING_MANAGER || role == Role.ADMIN) ? null : user.getId();
    }

    /**
     * ADMIN có thể quản trị JD/CV toàn hệ thống; RECRUITER chỉ sửa trên dữ liệu của chính mình.
     */
    public static Long scopedWriteUserId(User user) {
        Role role = user.getRole() == null ? Role.RECRUITER : user.getRole();
        return role == Role.ADMIN ? null : user.getId();
    }
}
