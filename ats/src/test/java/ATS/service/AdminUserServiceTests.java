package ATS.service;

import ATS.dto.AdminUserCreateRequest;
import ATS.dto.AdminUserResponse;
import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminUserServiceTests {
    private UserRepository users;
    private PasswordEncoder encoder;
    private AdminUserService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenReturn("encoded-hash");
        when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new AdminUserService(users, encoder);
    }

    @Test
    void createRejectsDuplicateEmailAndPersistsActiveUser() {
        when(users.existsByEmail("hm@example.com")).thenReturn(false);
        AdminUserResponse created = service.create(
                new AdminUserCreateRequest("Trần Quản Lý", "hm@example.com", "StrongPass1!", Role.HIRING_MANAGER));
        assertEquals(Role.HIRING_MANAGER, created.role());
        assertEquals(UserStatus.ACTIVE, created.userStatus());

        when(users.existsByEmail("hm@example.com")).thenReturn(true);
        ResponseStatusException conflict = assertThrows(ResponseStatusException.class,
                () -> service.create(new AdminUserCreateRequest("Dup", "hm@example.com", "StrongPass1!", Role.RECRUITER)));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void updateRoleAndStatusProtectSelfAndLastActiveAdmin() {
        User admin = new User();
        admin.setId(1L);
        admin.setEmail("admin@ats.local");
        admin.setRole(Role.ADMIN);
        admin.setUserStatus(UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.countByRoleAndUserStatusNot(Role.ADMIN, UserStatus.LOCKED)).thenReturn(1L);

        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateRole(1L, Role.RECRUITER, 1L)).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateStatus(1L, UserStatus.LOCKED, 1L)).getStatusCode());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> service.updateRole(1L, Role.RECRUITER, 99L)).getStatusCode());

        User recruiter = new User();
        recruiter.setId(2L);
        recruiter.setEmail("recruiter@ats.local");
        recruiter.setRole(Role.RECRUITER);
        recruiter.setUserStatus(UserStatus.ACTIVE);
        when(users.findById(2L)).thenReturn(Optional.of(recruiter));

        AdminUserResponse promoted = service.updateRole(2L, Role.HIRING_MANAGER, 1L);
        assertEquals(Role.HIRING_MANAGER, promoted.role());
        AdminUserResponse locked = service.updateStatus(2L, UserStatus.LOCKED, 1L);
        assertEquals(UserStatus.LOCKED, locked.userStatus());
    }
}
