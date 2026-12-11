package com.evms.Ev.managment.System.company.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EvCompanyRegistrationRequest(
        @NotBlank @Size(max = 200) String companyName,
        @Size(max = 100) String registrationNumber,
        @Size(max = 15) String gstNumber,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 128) String password,
        @NotBlank @Size(max = 20) String phoneNumber,
        @Size(max = 150) String contactPersonName,
        @Size(max = 255) String website,
        @Size(max = 16000) String description,
        @Size(max = 500) String address,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 100) String country,
        @Size(max = 20) String postalCode) {

    @Override
    public String toString() {
        return "EvCompanyRegistrationRequest[redacted]";
    }
}
