package ATS.config;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tự động tạo tài khoản ADMIN đầu tiên nếu hệ thống chưa có quản trị viên nào.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ats.admin.bootstrap.enabled", havingValue = "true", matchIfMissing = true)
public class AdminBootstrapRunner implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    @Value("${ats.admin.email:admin@ats.local}")
    private String adminEmail;

    @Value("${ats.admin.password:Admin@123456}")
    private String adminPassword;

    @Value("${ats.admin.full-name:Quản trị viên hệ thống}")
    private String adminFullName;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.countByRole(Role.ADMIN) > 0 || users.existsByEmail(adminEmail)) {
            return;
        }
        User admin = new User();
        admin.setFullName(adminFullName);
        admin.setEmail(adminEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        admin.setUserStatus(UserStatus.ACTIVE);
        users.save(admin);
        log.info("Initialized default ADMIN account: {}", adminEmail);
    }
}
