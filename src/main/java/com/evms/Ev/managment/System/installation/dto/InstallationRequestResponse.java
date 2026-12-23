package com.evms.Ev.managment.System.installation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import com.evms.Ev.managment.System.installation.enums.ChargerType;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;

public record InstallationRequestResponse(
        Long requestId,
        Long companyId,
        String companyName,
        String installationAddress,
        String city,
        String state,
        String country,
        String postalCode,
        ChargerType chargerType,
        LocalDate preferredInstallationDate,
        String additionalNotes,
        InstallationStatus status,
        int attemptNumber,
        LocalDateTime acceptedAt,
        LocalDateTime rejectedAt,
        String rejectionReason,
        String cancellationReason,
        LocalDateTime cancelledAt,
        QuotationResponse quotation,
        ScheduleResponse schedule,
        OffsetDateTime startedAt,
        OffsetDateTime completedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
