package com.evms.Ev.managment.System.installation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectionRequest(@NotBlank @Size(max = 500) String rejectionReason) {
}
