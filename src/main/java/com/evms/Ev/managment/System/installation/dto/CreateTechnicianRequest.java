package com.evms.Ev.managment.System.installation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTechnicianRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,40}") String employeeCode,
        @NotBlank @Size(max = 100) String displayName) {
}
