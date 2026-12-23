package com.evms.Ev.managment.System.installation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AttemptRequest<T extends Enum<T>>(@Positive int attemptNumber, @NotNull T reason,
        @Size(max = 1000) String remarks) {

    public enum MissedReason {
        CUSTOMER_UNAVAILABLE, TECHNICIAN_UNAVAILABLE, SITE_ACCESS_DENIED, WEATHER_CONDITIONS, OTHER
    }

    public enum FailureReason {
        ELECTRICAL_ISSUE, INCOMPATIBLE_WIRING, EQUIPMENT_FAILURE, SAFETY_CONCERN,
        MATERIAL_UNAVAILABLE, SITE_NOT_READY, OTHER
    }
}
