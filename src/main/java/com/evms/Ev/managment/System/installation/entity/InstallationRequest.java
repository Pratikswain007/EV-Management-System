package com.evms.Ev.managment.System.installation.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.evms.Ev.managment.System.common.entity.BaseEntity;
import com.evms.Ev.managment.System.company.entity.EvCompany;
import com.evms.Ev.managment.System.customer.entity.Customer;
import com.evms.Ev.managment.System.installation.enums.ChargerType;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "installation_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InstallationRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long requestId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private EvCompany company;

    @Column(name = "installation_address", nullable = false, length = 500)
    private String installationAddress;

    @Column(nullable = false, length = 100)
    private String city;

    @Column(nullable = false, length = 100)
    private String state;

    @Column(nullable = false, length = 100)
    private String country;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "charger_type", nullable = false, length = 30)
    private ChargerType chargerType;

    @Column(name = "preferred_installation_date")
    private LocalDate preferredInstallationDate;

    @Column(name = "additional_notes", length = 2000)
    private String additionalNotes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 30)
    private InstallationStatus status = InstallationStatus.PENDING;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Embedded
    private InstallationQuotation quotation;

    @Column(name = "starts_at_utc")
    private LocalDateTime startsAtUtc;

    @Column(name = "ends_at_utc")
    private LocalDateTime endsAtUtc;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber = 1;

    @Column(name = "started_at_utc")
    private LocalDateTime startedAtUtc;

    @Column(name = "completed_at_utc")
    private LocalDateTime completedAtUtc;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technician_id")
    private InstallationTechnician technician;

    public InstallationRequest(Customer customer, EvCompany company, String installationAddress,
            String city, String state, String country, String postalCode, ChargerType chargerType,
            LocalDate preferredInstallationDate, String additionalNotes, String idempotencyKey) {
        this.customer = customer;
        this.company = company;
        this.installationAddress = installationAddress;
        this.city = city;
        this.state = state;
        this.country = country;
        this.postalCode = postalCode;
        this.chargerType = chargerType;
        this.preferredInstallationDate = preferredInstallationDate;
        this.additionalNotes = additionalNotes;
        this.idempotencyKey = idempotencyKey;
    }

    public void schedule(LocalDateTime start, LocalDateTime end) {
        if (status != InstallationStatus.ACCEPTED) {
            attemptNumber++;
        }
        startsAtUtc = start;
        endsAtUtc = end;
        status = InstallationStatus.SCHEDULED;
    }

    public void closeUnsuccessfulVisit(InstallationStatus outcome) {
        status = outcome;
        technician = null;
        startsAtUtc = null;
        endsAtUtc = null;
        startedAtUtc = null;
    }

    public void assignTechnician(InstallationTechnician technician) {
        this.technician = technician;
    }

    public void start(LocalDateTime nowUtc) {
        status = InstallationStatus.IN_PROGRESS;
        startedAtUtc = nowUtc;
    }

    public void complete(LocalDateTime nowUtc) {
        status = InstallationStatus.COMPLETED;
        completedAtUtc = nowUtc;
    }

    public void issueQuotation(InstallationQuotation quotation) {
        this.quotation = quotation;
    }

    public void accept() {
        status = InstallationStatus.ACCEPTED;
        acceptedAt = LocalDateTime.now();
    }

    public void reject(String reason) {
        status = InstallationStatus.REJECTED;
        rejectedAt = LocalDateTime.now();
        rejectionReason = reason;
    }

    public void cancel(String reason) {
        status = InstallationStatus.CANCELLED;
        cancellationReason = reason;
        cancelledAt = LocalDateTime.now();
    }
}
