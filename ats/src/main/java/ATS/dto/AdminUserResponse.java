package ATS.dto;

import ATS.enums.Role;
import ATS.enums.UserStatus;

import java.time.LocalDateTime;

public record AdminUserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        UserStatus userStatus,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
