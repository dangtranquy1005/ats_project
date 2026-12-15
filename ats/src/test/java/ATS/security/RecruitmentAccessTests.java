package ATS.security;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import ATS.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RecruitmentAccessTests {
    private final UserService users = mock(UserService.class);
    private final JobRepository jobs = mock(JobRepository.class);
    private final CVRepository cvs = mock(CVRepository.class);
    private final RecruitmentAccess access = new RecruitmentAccess(users, jobs, cvs);

    @Test
    void recruiterUsesTheirOwnIdForJobAndCvOperations() {
        Authentication actor = account(Role.RECRUITER);

        assertEquals(42L, access.jobOwnerScope(100L, actor));
        assertEquals(42L, access.cvOwnerScope(200L, actor));
        verifyNoInteractions(jobs, cvs);
    }

    @Test
    void adminUsesTheResourceOwnersScope() {
        Authentication actor = account(Role.ADMIN);
        when(jobs.findOwnerId(100L)).thenReturn(Optional.of(7L));
        when(cvs.findJobOwnerId(200L)).thenReturn(Optional.of(7L));

        assertEquals(7L, access.jobOwnerScope(100L, actor));
        assertEquals(7L, access.cvOwnerScope(200L, actor));
        assertEquals(42L, access.currentUser(actor).getId());
    }

    @Test
    void missingResourceStillReturnsNotFoundForAdmin() {
        Authentication actor = account(Role.ADMIN);
        when(jobs.findOwnerId(100L)).thenReturn(Optional.empty());
        when(cvs.findJobOwnerId(200L)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> access.jobOwnerScope(100L, actor)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> access.cvOwnerScope(200L, actor)).getStatusCode());
    }

    private Authentication account(Role role) {
        String email = "account@example.com";
        User user = new User();
        user.setId(42L);
        user.setRole(role);
        when(users.findByEmail(email)).thenReturn(user);
        return UsernamePasswordAuthenticationToken.authenticated(email, null, List.of());
    }
}
