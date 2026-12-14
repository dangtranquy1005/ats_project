package ATS.controller;

import ATS.dto.*;
import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.security.SecurityUtils;
import ATS.service.AdminUserService;
import ATS.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('USER_MANAGE')")
public class AdminUserController {
    private final AdminUserService adminUsers;
    private final UserService users;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_READ')")
    public PageResponse<AdminUserResponse> list(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminUsers.list(search, role, status, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminUserResponse create(@RequestBody AdminUserCreateRequest request) {
        return adminUsers.create(request);
    }

    @PatchMapping("/{id}/role")
    public AdminUserResponse updateRole(
            @PathVariable Long id,
            @RequestBody UpdateUserRoleRequest request,
            Authentication auth) {
        User actor = SecurityUtils.requireUser(auth, users);
        return adminUsers.updateRole(id, request == null ? null : request.role(), actor.getId());
    }

    @PatchMapping("/{id}/status")
    public AdminUserResponse updateStatus(
            @PathVariable Long id,
            @RequestBody UpdateUserStatusRequest request,
            Authentication auth) {
        User actor = SecurityUtils.requireUser(auth, users);
        return adminUsers.updateStatus(id, request == null ? null : request.status(), actor.getId());
    }
}
