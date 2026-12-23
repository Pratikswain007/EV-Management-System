package com.evms.Ev.managment.System.installation.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CompletionReportRequest(
        @Positive int reportVersion,
        @NotBlank @Size(max = 100) String chargerBrand,
        @NotBlank @Size(max = 100) String chargerModel,
        @NotBlank @Size(max = 128) String serialNumber,
        @NotNull @Positive @Digits(integer = 6, fraction = 3) BigDecimal powerRatingKw,
        @NotNull Boolean safetyCheckPassed,
        @NotNull Boolean chargingTestPassed,
        @Size(max = 2000) String installationRemarks) {
}
