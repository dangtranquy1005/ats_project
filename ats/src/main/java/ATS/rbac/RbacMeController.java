package ATS.rbac;

import ATS.rbac.dto.RbacDtos.UserRolesResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Trả Role + Permission hiệu lực của user đang đăng nhập — chỉ cần đăng nhập, không cần quyền riêng.
 * Frontend dùng để ẩn/hiện menu, nhưng việc kiểm tra thật vẫn nằm ở server (mục 7.1).
 */
@RestController
@RequestMapping("/api/v1/rbac/me")
@Tag(name = "RBAC")
public class RbacMeController {

    private final RbacAdminService service;

    public RbacMeController(RbacAdminService service) {
        this.service = service;
    }

    @Operation(summary = "Role và Permission của tài khoản đang đăng nhập")
    @GetMapping
    public UserRolesResponse me(Authentication auth) {
        if (auth == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return service.me(auth.getName());
    }
}
