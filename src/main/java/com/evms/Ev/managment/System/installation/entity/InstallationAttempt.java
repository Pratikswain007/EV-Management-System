package com.evms.Ev.managment.System.installation.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.evms.Ev.managment.System.installation.enums.AttemptOutcome;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "installation_attempts")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InstallationAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long attemptId;

    private Long requestId;

    private int attemptNumber;

    private Long technicianId;

    private LocalDateTime scheduledStartUtc;

    private LocalDateTime scheduledEndUtc;

    private LocalDateTime startedAtUtc;

    private LocalDateTime endedAtUtc;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private AttemptOutcome outcome;

    private String reasonCode;

    private String remarks;

    public InstallationAttempt(InstallationRequest request, AttemptOutcome outcome, LocalDateTime end,
            String reasonCode, String remarks) {
        requestId = request.getRequestId();
        attemptNumber = request.getAttemptNumber();
        technicianId = request.getTechnician() == null ? null : request.getTechnician().getTechnicianId();
        scheduledStartUtc = request.getStartsAtUtc();
        scheduledEndUtc = request.getEndsAtUtc();
        startedAtUtc = request.getStartedAtUtc();
        endedAtUtc = end;
        this.outcome = outcome;
        this.reasonCode = reasonCode;
        this.remarks = remarks;
    }
}
