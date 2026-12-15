package ATS.service;

import ATS.dto.UserDto;
import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import ATS.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link UserServiceImpl#RegisterUser(UserDto)}. Mỗi test theo cấu trúc
 * Arrange - Act - Assert và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class UserServiceImplTests {

    private UserRepository repo;
    private PasswordEncoder encoder;
    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        repo = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        when(encoder.encode("Secret123!")).thenReturn("hashed-password");
        when(repo.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new UserServiceImpl(repo, encoder);
    }

    private UserDto registrationWithRole(Role requestedRole) {
        UserDto dto = new UserDto();
        dto.setFullname("Nguyễn Văn A");
        dto.setEmail("a@example.com");
        dto.setPassword("Secret123!");
        dto.setRole(requestedRole);
        return dto;
    }

    @Test
    void RegisterUser_RequestedAdminRole_ForcesRecruiterRole() {
        // Arrange
        UserDto dto = registrationWithRole(Role.ADMIN);

        // Act
        User saved = service.RegisterUser(dto);

        // Assert
        assertEquals(Role.RECRUITER, saved.getRole());
    }

    @Test
    void RegisterUser_Always_SetsActiveStatus() {
        // Arrange
        UserDto dto = registrationWithRole(Role.ADMIN);

        // Act
        User saved = service.RegisterUser(dto);

        // Assert
        assertEquals(UserStatus.ACTIVE, saved.getUserStatus());
    }

    @Test
    void RegisterUser_PlainPassword_StoresEncodedPassword() {
        // Arrange
        UserDto dto = registrationWithRole(Role.RECRUITER);

        // Act
        User saved = service.RegisterUser(dto);

        // Assert
        assertEquals("hashed-password", saved.getPasswordHash());
    }
}
