package com.evms.Ev.managment.System.company.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EvCompanyProfileRequest(
        @Size(max = 150) String contactPersonName,
        @Size(max = 255) String website,
        @Size(max = 16000) String description,
        @NotBlank @Size(max = 20) String phoneNumber,
        @Size(max = 500) String address,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 100) String country,
        @Size(max = 20) String postalCode) {
}
