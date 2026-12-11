package com.evms.Ev.managment.System.company.dto;

import java.time.LocalDateTime;

import com.evms.Ev.managment.System.common.enums.AccountStatus;
import com.evms.Ev.managment.System.common.enums.VerificationStatus;

public record EvCompanyResponse(
        Long companyId,
        String companyName,
        String registrationNumber,
        String gstNumber,
        String email,
        String phoneNumber,
        String contactPersonName,
        String website,
        String description,
        String address,
        String city,
        String state,
        String country,
        String postalCode,
        AccountStatus status,
        VerificationStatus verificationStatus,
        boolean emailVerified,
        boolean phoneVerified,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
