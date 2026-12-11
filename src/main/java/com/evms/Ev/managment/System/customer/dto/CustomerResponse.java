package com.evms.Ev.managment.System.customer.dto;

import java.time.LocalDateTime;

import com.evms.Ev.managment.System.common.enums.AccountStatus;

public record CustomerResponse(
        Long customerId,
        String firstName,
        String lastName,
        String email,
        String phoneNumber,
        String address,
        String city,
        String state,
        String country,
        String postalCode,
        AccountStatus status,
        boolean emailVerified,
        boolean phoneVerified,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
