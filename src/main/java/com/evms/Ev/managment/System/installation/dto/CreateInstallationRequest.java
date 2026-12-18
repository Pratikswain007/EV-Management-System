package com.evms.Ev.managment.System.installation.dto;

import java.time.LocalDate;

import com.evms.Ev.managment.System.installation.enums.ChargerType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateInstallationRequest(
        @NotNull @Positive Long companyId,
        @NotBlank @Size(max = 500) String installationAddress,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Size(max = 100) String country,
        @NotBlank @Size(max = 20) String postalCode,
        @NotNull ChargerType chargerType,
        LocalDate preferredInstallationDate,
        @Size(max = 2000) String additionalNotes) {
}
