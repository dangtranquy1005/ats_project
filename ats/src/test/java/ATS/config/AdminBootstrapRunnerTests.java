package ATS.config;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link AdminBootstrapRunner}. Mỗi test theo cấu trúc Arrange - Act - Assert
 * và đặt tên TenPhuongThuc_DieuKienDauVao_KetQuaMongDoi.
 */
class AdminBootstrapRunnerTests {

    private UserRepository users;
    private PasswordEncoder encoder;
    private AdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        when(encoder.encode("Admin@123456")).thenReturn("encoded");

        runner = new AdminBootstrapRunner(users, encoder);
        ReflectionTestUtils.setField(runner, "adminEmail", "admin@ats.local");
        ReflectionTestUtils.setField(runner, "adminPassword", "Admin@123456");
        ReflectionTestUtils.setField(runner, "adminFullName", "Admin");
    }

    @Test
    void run_NoExistingAdmin_PersistsActiveAdminWithEncodedPassword() {
        // Arrange
        when(users.countByRole(Role.ADMIN)).thenReturn(0L);
        when(users.existsByEmail("admin@ats.local")).thenReturn(false);

        // Act
        runner.run(new DefaultApplicationArguments());

        // Assert
        verify(users).save(argThat(u -> u.getRole() == Role.ADMIN
                && u.getUserStatus() == UserStatus.ACTIVE
                && "admin@ats.local".equals(u.getEmail())
                && "encoded".equals(u.getPasswordHash())));
    }

    @Test
    void run_AdminAlreadyExists_DoesNotCreateAnotherAdmin() {
        // Arrange
        when(users.countByRole(Role.ADMIN)).thenReturn(1L);

        // Act
        runner.run(new DefaultApplicationArguments());

        // Assert
        verify(users, never()).save(any(User.class));
    }
}
