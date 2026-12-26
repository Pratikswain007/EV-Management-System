package com.evms.Ev.managment.System.installation.service;

import com.evms.Ev.managment.System.notification.NotificationEvents;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.dto.CompletionReportRequest;
import com.evms.Ev.managment.System.installation.dto.CompletionReportResponse;
import com.evms.Ev.managment.System.installation.entity.CompletionReport;
import com.evms.Ev.managment.System.installation.enums.ConfirmationStatus;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.repository.CompletionReportRepository;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompletionReportService {
    private final NotificationEvents events;
    private final com.evms.Ev.managment.System.charger.ChargerRegistry chargers;

    private final CompanyInstallationAccess access;
    private final InstallationRequestRepository requests;
    private final CompletionReportRepository reports;

    public CompletionReportResponse forCompany(long companyId, long id, Integer version) {
        if (!requests.existsByRequestIdAndCompany_CompanyId(id, companyId)) {
            throw CompanyInstallationAccess.notFound();
        }
        return CompletionReportResponse.from(findReport(id, version));
    }

    public CompletionReportResponse forCustomer(long customerId, long id, Integer version) {
        if (!requests.existsByRequestIdAndCustomer_CustomerId(id, customerId)) {
            throw CompanyInstallationAccess.notFound();
        }
        return CompletionReportResponse.from(findReport(id, version));
    }

    private CompletionReport findReport(long id, Integer version) {
        var report = version == null ? reports.findFirstByRequestIdOrderByReportVersionDesc(id)
                : reports.findByRequestIdAndReportVersion(id, version);
        return report.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found."));
    }

    // Both writers lock the same installation before reading the latest revision.
    @Transactional
    public CompletionReportResponse submit(long companyId, long id, CompletionReportRequest input) {
        var request = access.lockAssignedRequest(companyId, id);
        if (request.getStatus() != InstallationStatus.COMPLETED) {
            throw conflict("Complete the installation before submitting a report.");
        }
        var latest = reports.findFirstByRequestIdOrderByReportVersionDesc(id);
        if (latest.isPresent()) {
            var previous = latest.get();
            if (previous.getReportVersion() == input.reportVersion() && previous.matches(input)) {
                return CompletionReportResponse.from(previous);
            }
            if (previous.getConfirmationStatus() != ConfirmationStatus.CORRECTION_REQUESTED
                    || input.reportVersion() != previous.getReportVersion() + 1) {
                throw conflict("Only the next revision of a report awaiting correction can be submitted.");
            }
        } else if (input.reportVersion() != 1) {
            throw conflict("The first report must use version 1.");
        }
        events.installation(id, true, "REPORT_AVAILABLE");
        return CompletionReportResponse.from(reports.save(new CompletionReport(id, input, nowUtc())));
    }

    @Transactional
    public CompletionReportResponse confirm(long customerId, long id, int version) {
        var report = lockForReview(customerId, id, version);
        if (report.getConfirmationStatus() == ConfirmationStatus.CONFIRMED) {
            return CompletionReportResponse.from(report);
        }
        if (!report.isSafetyCheckPassed() || !report.isChargingTestPassed()) {
            throw conflict("Both checks must pass before confirmation. Request a correction.");
        }
        report.confirm(reviewTime(report));
        // Flush the shared persistence context before the registry reads the confirmation via JDBC.
        requests.flush();
        chargers.register(id, "CUSTOMER:" + customerId);
        events.installation(id, false, "REPORT_CONFIRMED");
        return CompletionReportResponse.from(report);
    }

    @Transactional
    public CompletionReportResponse requestCorrection(long customerId, long id, int version, String feedback) {
        var report = lockForReview(customerId, id, version);
        if (report.getConfirmationStatus() == ConfirmationStatus.CORRECTION_REQUESTED
                && Objects.equals(report.getCustomerFeedback(), feedback.strip())) {
            return CompletionReportResponse.from(report);
        }
        report.requestCorrection(feedback.strip(), reviewTime(report));
        events.installation(id, false, "CORRECTION_REQUESTED");
        return CompletionReportResponse.from(report);
    }

    private CompletionReport lockForReview(long customerId, long id, int version) {
        requests.findLockedByRequestIdAndCustomer_CustomerId(id, customerId)
                .orElseThrow(CompanyInstallationAccess::notFound);
        var report = findReport(id, null);
        if (report.getReportVersion() != version) {
            throw conflict("Review the latest report version before responding.");
        }
        return report;
    }

    private static LocalDateTime reviewTime(CompletionReport report) {
        if (report.getConfirmationStatus() != ConfirmationStatus.PENDING_CONFIRMATION) {
            throw conflict("This report already has a customer decision.");
        }
        var now = nowUtc();
        if (now.isBefore(report.getSubmittedAtUtc())) {
            throw conflict("Review time cannot precede submission.");
        }
        return now;
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
