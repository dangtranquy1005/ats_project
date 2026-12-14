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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceImplTests {
    private UserRepository repo;
    private PasswordEncoder encoder;
    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        repo = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        when(encoder.encode("Secret123!")).thenReturn("hashed-password");
        when(repo.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new UserServiceImpl(repo, encoder);
    }

    @Test
    void registerUserAlwaysForcesRecruiterRoleAndActiveStatus() {
        UserDto dto = new UserDto();
        dto.setFullname("Nguyễn Văn A");
        dto.setEmail("a@example.com");
        dto.setPassword("Secret123!");
        dto.setRole(Role.ADMIN);

        User saved = service.RegisterUser(dto);
        assertEquals(Role.RECRUITER, saved.getRole());
        assertEquals(UserStatus.ACTIVE, saved.getUserStatus());
        assertEquals("hashed-password", saved.getPasswordHash());
    }
}
