package com.evms.Ev.managment.System.installation.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.evms.Ev.managment.System.installation.dto.CompletionReportRequest;
import com.evms.Ev.managment.System.installation.enums.ConfirmationStatus;

import jakarta.persistence.Column;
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
@Table(name = "installation_completion_reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompletionReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long reportId;

    private Long requestId;

    private int reportVersion;

    private String chargerBrand;

    private String chargerModel;

    private String serialNumber;

    @Column(precision = 9, scale = 3)
    private BigDecimal powerRatingKw;

    private boolean safetyCheckPassed;

    private boolean chargingTestPassed;

    private String installationRemarks;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ConfirmationStatus confirmationStatus = ConfirmationStatus.PENDING_CONFIRMATION;

    private String customerFeedback;

    private LocalDateTime submittedAtUtc;

    private LocalDateTime confirmedAtUtc;

    private LocalDateTime correctionRequestedAtUtc;

    public CompletionReport(long requestId, CompletionReportRequest input, LocalDateTime submittedAt) {
        this.requestId = requestId;
        reportVersion = input.reportVersion();
        chargerBrand = input.chargerBrand();
        chargerModel = input.chargerModel();
        serialNumber = input.serialNumber();
        powerRatingKw = input.powerRatingKw();
        safetyCheckPassed = input.safetyCheckPassed();
        chargingTestPassed = input.chargingTestPassed();
        installationRemarks = input.installationRemarks();
        submittedAtUtc = submittedAt;
    }

    public boolean matches(CompletionReportRequest input) {
        return chargerBrand.equals(input.chargerBrand()) && chargerModel.equals(input.chargerModel())
                && serialNumber.equals(input.serialNumber()) && powerRatingKw.compareTo(input.powerRatingKw()) == 0
                && safetyCheckPassed == input.safetyCheckPassed() && chargingTestPassed == input.chargingTestPassed()
                && Objects.equals(installationRemarks, input.installationRemarks());
    }

    public void confirm(LocalDateTime now) {
        confirmationStatus = ConfirmationStatus.CONFIRMED;
        confirmedAtUtc = now;
    }

    public void requestCorrection(String feedback, LocalDateTime now) {
        confirmationStatus = ConfirmationStatus.CORRECTION_REQUESTED;
        customerFeedback = feedback;
        correctionRequestedAtUtc = now;
    }
}
