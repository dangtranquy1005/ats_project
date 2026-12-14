package ATS.config;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminBootstrapRunnerTests {
    @Test
    void createsDefaultAdminOnlyWhenNoneExists() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode("Admin@123456")).thenReturn("encoded");
        when(users.countByRole(Role.ADMIN)).thenReturn(0L);
        when(users.existsByEmail("admin@ats.local")).thenReturn(false);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(users, encoder);
        ReflectionTestUtils.setField(runner, "adminEmail", "admin@ats.local");
        ReflectionTestUtils.setField(runner, "adminPassword", "Admin@123456");
        ReflectionTestUtils.setField(runner, "adminFullName", "Admin");

        runner.run(new DefaultApplicationArguments());
        verify(users).save(argThat(u -> u.getRole() == Role.ADMIN
                && u.getUserStatus() == UserStatus.ACTIVE
                && "admin@ats.local".equals(u.getEmail())
                && "encoded".equals(u.getPasswordHash())));

        reset(users);
        when(users.countByRole(Role.ADMIN)).thenReturn(1L);
        runner.run(new DefaultApplicationArguments());
        verify(users, never()).save(any(User.class));
    }
}
