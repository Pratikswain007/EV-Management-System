package com.evms.Ev.managment.System.admin.dto;

import java.time.LocalDateTime;

import com.evms.Ev.managment.System.common.enums.AccountStatus;

public record AdminResponse(
        Long adminId,
        String fullName,
        String email,
        String phoneNumber,
        AccountStatus status,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
