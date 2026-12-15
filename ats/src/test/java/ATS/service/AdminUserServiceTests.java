package ATS.service;

import ATS.dto.AdminUserCreateRequest;
import ATS.dto.AdminUserResponse;
import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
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
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service = new AdminUserService(users, encoder);
    }

    private User user(Long id, String email, Role role, UserStatus status) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setFullName(email);
        user.setRole(role);
        user.setUserStatus(status);
        return user;
    }

    @Test
    void create_validRequest_persistsActiveUserWithEncodedPasswordAndRequestedRole() {
        // Arrange
        when(users.existsByEmail("hm@example.com")).thenReturn(false);
        AdminUserCreateRequest request =
                new AdminUserCreateRequest("Trần Quản Lý", "hm@example.com", "StrongPass1!", Role.HIRING_MANAGER);

        // Act
        AdminUserResponse created = service.create(request);

        // Assert
        assertEquals(Role.HIRING_MANAGER, created.role());
        assertEquals(UserStatus.ACTIVE, created.userStatus());
        assertEquals("hm@example.com", created.email());
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertEquals("encoded-hash", saved.getValue().getPasswordHash());
        assertEquals(UserStatus.ACTIVE, saved.getValue().getUserStatus());
    }

    @Test
    void create_existingEmail_throwsConflict() {
        // Arrange
        when(users.existsByEmail("hm@example.com")).thenReturn(true);
        AdminUserCreateRequest request =
                new AdminUserCreateRequest("Dup", "hm@example.com", "StrongPass1!", Role.RECRUITER);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(users, never()).save(any(User.class));
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(delimiter = '|', value = {
            "missing full name  | ''             | recruiter@example.com | StrongPass1!",
            "malformed email    | Recruiter Name | not-an-email          | StrongPass1!",
            "password too short | Recruiter Name | recruiter@example.com | short",
    })
    void create_invalidInput_throwsBadRequest(String caseName, String fullName, String email, String password) {
        // Arrange
        AdminUserCreateRequest request =
                new AdminUserCreateRequest(fullName, email, password, Role.RECRUITER);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void create_missingRole_throwsBadRequest() {
        // Arrange
        AdminUserCreateRequest request =
                new AdminUserCreateRequest("Recruiter Name", "recruiter@example.com", "StrongPass1!", null);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> service.create(request));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateRole_unknownAccount_throwsNotFound() {
        // Arrange
        when(users.findById(99L)).thenReturn(Optional.empty());

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateRole(99L, Role.RECRUITER, 1L));

        // Assert
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateRole_actorChangesOwnRole_throwsConflict() {
        // Arrange
        User admin = user(1L, "admin@ats.local", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(admin));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateRole(1L, Role.RECRUITER, 1L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(Role.ADMIN, admin.getRole());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateRole_demotingLastActiveAdmin_throwsConflict() {
        // Arrange
        User admin = user(1L, "admin@ats.local", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.countByRoleAndUserStatusNot(Role.ADMIN, UserStatus.LOCKED)).thenReturn(1L);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateRole(1L, Role.RECRUITER, 99L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(Role.ADMIN, admin.getRole());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateRole_recruiter_promotesToHiringManager() {
        // Arrange
        User recruiter = user(2L, "recruiter@ats.local", Role.RECRUITER, UserStatus.ACTIVE);
        when(users.findById(2L)).thenReturn(Optional.of(recruiter));

        // Act
        AdminUserResponse promoted = service.updateRole(2L, Role.HIRING_MANAGER, 1L);

        // Assert
        assertEquals(Role.HIRING_MANAGER, promoted.role());
        assertEquals(Role.HIRING_MANAGER, recruiter.getRole());
        assertNotNull(recruiter.getUpdatedAt());
        verify(users).save(recruiter);
    }

    @Test
    void updateStatus_lockOwnAccount_throwsConflict() {
        // Arrange
        User admin = user(1L, "admin@ats.local", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(admin));

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateStatus(1L, UserStatus.LOCKED, 1L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(UserStatus.ACTIVE, admin.getUserStatus());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateStatus_lockLastActiveAdmin_throwsConflict() {
        // Arrange
        User admin = user(1L, "admin@ats.local", Role.ADMIN, UserStatus.ACTIVE);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.countByRoleAndUserStatusNot(Role.ADMIN, UserStatus.LOCKED)).thenReturn(1L);

        // Act
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.updateStatus(1L, UserStatus.LOCKED, 2L));

        // Assert
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(UserStatus.ACTIVE, admin.getUserStatus());
        verify(users, never()).save(any(User.class));
    }

    @Test
    void updateStatus_recruiter_locksAccount() {
        // Arrange
        User recruiter = user(2L, "recruiter@ats.local", Role.RECRUITER, UserStatus.ACTIVE);
        when(users.findById(2L)).thenReturn(Optional.of(recruiter));

        // Act
        AdminUserResponse locked = service.updateStatus(2L, UserStatus.LOCKED, 1L);

        // Assert
        assertEquals(UserStatus.LOCKED, locked.userStatus());
        assertEquals(UserStatus.LOCKED, recruiter.getUserStatus());
        assertNotNull(recruiter.getUpdatedAt());
        verify(users).save(recruiter);
    }
}
