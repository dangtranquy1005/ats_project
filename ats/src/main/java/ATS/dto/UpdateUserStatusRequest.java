package ATS.dto;

import ATS.enums.UserStatus;

public record UpdateUserStatusRequest(UserStatus status) {}
