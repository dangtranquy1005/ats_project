package ATS.security;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.repository.CVRepository;
import ATS.repository.JobRepository;
import ATS.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
public class RecruitmentAccess {
    private final UserService users;
    private final JobRepository jobs;
    private final CVRepository cvs;

    public User currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        User user = users.findByEmail(authentication.getName());
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return user;
    }

    public Long jobOwnerScope(Long jobId, Authentication authentication) {
        User actor = currentUser(authentication);
        if (actor.getRole() != Role.ADMIN) {
            return actor.getId();
        }
        // The business service still applies its ownership check and normal state rules.
        return jobs.findOwnerId(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy JD"));
    }

    public Long cvOwnerScope(Long cvId, Authentication authentication) {
        User actor = currentUser(authentication);
        if (actor.getRole() != Role.ADMIN) {
            return actor.getId();
        }
        return cvs.findJobOwnerId(cvId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ"));
    }
}
