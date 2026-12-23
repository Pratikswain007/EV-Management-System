package com.evms.Ev.managment.System.installation.dto;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.evms.Ev.managment.System.installation.entity.InstallationAttempt;
import com.evms.Ev.managment.System.installation.enums.AttemptOutcome;

public record InstallationAttemptResponse(int attemptNumber, Long technicianId,
        OffsetDateTime scheduledStart, OffsetDateTime scheduledEnd, OffsetDateTime startedAt,
        OffsetDateTime endedAt, AttemptOutcome outcome, String reasonCode,
        @JsonInclude(JsonInclude.Include.NON_NULL) String remarks) {

    public static InstallationAttemptResponse from(InstallationAttempt attempt, boolean includeRemarks) {
        return new InstallationAttemptResponse(attempt.getAttemptNumber(), attempt.getTechnicianId(),
                utc(attempt.getScheduledStartUtc()), utc(attempt.getScheduledEndUtc()),
                utc(attempt.getStartedAtUtc()), utc(attempt.getEndedAtUtc()), attempt.getOutcome(),
                attempt.getReasonCode(), includeRemarks ? attempt.getRemarks() : null);
    }

    private static OffsetDateTime utc(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }
}
