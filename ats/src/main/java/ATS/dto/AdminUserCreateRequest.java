package ATS.dto;

import ATS.enums.Role;

public record AdminUserCreateRequest(
        String fullName,
        String email,
        String password,
        Role role
) {}
