package ATS.repository;

import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import org.jetbrains.annotations.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    Optional<User> findById(Long id);

    Page<User> findAll(@NotNull Pageable pageable);

    long countByRole(Role role);

    long countByRoleAndUserStatusNot(Role role, UserStatus status);

    User save(@NotNull User user);
}
