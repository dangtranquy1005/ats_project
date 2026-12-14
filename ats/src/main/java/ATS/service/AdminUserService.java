package ATS.service;

import ATS.dto.*;
import ATS.entities.User;
import ATS.enums.Role;
import ATS.enums.UserStatus;
import ATS.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminUserService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> list(String search, Role role, UserStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page >= 0 và size trong [1, 100]");
        }
        String keyword = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!keyword.isEmpty()) {
                String pattern = "%" + keyword + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)
                ));
            }
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("userStatus"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<User> result = users.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.<AdminUserResponse>builder()
                .content(result.getContent().stream().map(this::toResponse).toList())
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .isFirst(result.isFirst())
                .isLast(result.isLast())
                .build();
    }

    public AdminUserResponse create(AdminUserCreateRequest request) {
        if (request == null || request.fullName() == null || request.fullName().isBlank()
                || request.fullName().strip().length() > 255
                || request.email() == null || request.email().strip().length() > 255
                || !request.email().strip().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || request.password() == null || request.password().length() < 8
                || request.password().getBytes(StandardCharsets.UTF_8).length > 72
                || request.role() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Họ tên, email hợp lệ, vai trò và mật khẩu từ 8 ký tự (tối đa 72 byte) là bắt buộc");
        }
        String email = request.email().strip();
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã tồn tại trong hệ thống");
        }
        User user = new User();
        user.setFullName(request.fullName().strip());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setUserStatus(UserStatus.ACTIVE);
        return toResponse(users.save(user));
    }

    public AdminUserResponse updateRole(Long targetId, Role role, Long actorId) {
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vai trò không hợp lệ");
        }
        User target = users.findById(targetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if (actorId != null && target.getId() == actorId && role != target.getRole()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể tự thay đổi vai trò của chính mình");
        }
        if (target.getRole() == Role.ADMIN && role != Role.ADMIN && isLastActiveAdmin(target)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Hệ thống phải giữ lại ít nhất một quản trị viên đang hoạt động");
        }
        target.setRole(role);
        target.setUpdatedAt(LocalDateTime.now());
        return toResponse(users.save(target));
    }

    public AdminUserResponse updateStatus(Long targetId, UserStatus status, Long actorId) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái không hợp lệ");
        }
        User target = users.findById(targetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
        if (actorId != null && target.getId() == actorId && status == UserStatus.LOCKED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể tự khóa tài khoản đang đăng nhập");
        }
        if (target.getRole() == Role.ADMIN && status == UserStatus.LOCKED && isLastActiveAdmin(target)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể khóa quản trị viên đang hoạt động cuối cùng");
        }
        target.setUserStatus(status);
        target.setUpdatedAt(LocalDateTime.now());
        return toResponse(users.save(target));
    }

    private boolean isLastActiveAdmin(User target) {
        return target.getUserStatus() != UserStatus.LOCKED
                && users.countByRoleAndUserStatusNot(Role.ADMIN, UserStatus.LOCKED) <= 1;
    }

    private AdminUserResponse toResponse(User user) {
        Role role = user.getRole() == null ? Role.RECRUITER : user.getRole();
        UserStatus status = user.getUserStatus() == null ? UserStatus.ACTIVE : user.getUserStatus();
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                role,
                status,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
