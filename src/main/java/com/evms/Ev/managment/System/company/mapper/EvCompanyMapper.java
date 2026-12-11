package com.evms.Ev.managment.System.company.mapper;

import com.evms.Ev.managment.System.company.dto.EvCompanyResponse;
import com.evms.Ev.managment.System.company.entity.EvCompany;

public final class EvCompanyMapper {

    private EvCompanyMapper() {
    }

    public static EvCompanyResponse toResponse(EvCompany company) {
        return new EvCompanyResponse(
                company.getCompanyId(),
                company.getCompanyName(),
                company.getRegistrationNumber(),
                company.getGstNumber(),
                company.getEmail(),
                company.getPhoneNumber(),
                company.getContactPersonName(),
                company.getWebsite(),
                company.getDescription(),
                company.getAddress(),
                company.getCity(),
                company.getState(),
                company.getCountry(),
                company.getPostalCode(),
                company.getStatus(),
                company.getVerificationStatus(),
                company.isEmailVerified(),
                company.isPhoneVerified(),
                company.getLastLoginAt(),
                company.getCreatedAt(),
                company.getUpdatedAt());
    }
}
