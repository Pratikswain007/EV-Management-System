package com.evms.Ev.managment.System.installation.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.evms.Ev.managment.System.installation.entity.CompletionReport;
import com.evms.Ev.managment.System.installation.enums.ConfirmationStatus;

public record CompletionReportResponse(
        Long reportId,
        Long requestId,
        int reportVersion,
        String chargerBrand,
        String chargerModel,
        String serialNumber,
        BigDecimal powerRatingKw,
        boolean safetyCheckPassed,
        boolean chargingTestPassed,
        String installationRemarks,
        ConfirmationStatus confirmationStatus,
        String customerFeedback,
        OffsetDateTime submittedAt,
        OffsetDateTime confirmedAt,
        OffsetDateTime correctionRequestedAt) {

    public static CompletionReportResponse from(CompletionReport report) {
        return new CompletionReportResponse(
                report.getReportId(),
                report.getRequestId(),
                report.getReportVersion(),
                report.getChargerBrand(),
                report.getChargerModel(),
                report.getSerialNumber(),
                report.getPowerRatingKw(),
                report.isSafetyCheckPassed(),
                report.isChargingTestPassed(),
                report.getInstallationRemarks(),
                report.getConfirmationStatus(),
                report.getCustomerFeedback(),
                utc(report.getSubmittedAtUtc()),
                utc(report.getConfirmedAtUtc()),
                utc(report.getCorrectionRequestedAtUtc()));
    }

    private static OffsetDateTime utc(LocalDateTime time) {
        return time == null ? null : time.atOffset(ZoneOffset.UTC);
    }
}
