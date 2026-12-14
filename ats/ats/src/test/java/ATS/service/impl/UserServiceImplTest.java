package ATS.service.impl;

import ATS.dto.UserDto;
import ATS.entities.User;
import ATS.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepo;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void registerUser_ShouldSaveUser() {
        UserDto dto = new UserDto();
        dto.setFullname("Test User");
        dto.setEmail("test@test.com");
        dto.setPassword("password");

        when(passwordEncoder.encode("password")).thenReturn("encodedPassword");
        when(userRepo.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        User result = userService.RegisterUser(dto);

        assertNotNull(result);
        assertEquals("Test User", result.getFullName());
        assertEquals("encodedPassword", result.getPasswordHash());
        verify(userRepo).save(any(User.class));
    }
}
