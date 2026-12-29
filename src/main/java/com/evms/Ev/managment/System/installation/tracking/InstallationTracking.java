package com.evms.Ev.managment.System.installation.tracking;

import com.evms.Ev.managment.System.installation.dto.InstallationRequestResponse;
import com.evms.Ev.managment.System.installation.dto.ScheduleResponse;
import com.evms.Ev.managment.System.installation.enums.InstallationStatus;
import com.evms.Ev.managment.System.installation.service.CompanyInstallationService;
import com.evms.Ev.managment.System.installation.service.CustomerInstallationService;
import com.evms.Ev.managment.System.payment.PaymentBalances;
import com.evms.Ev.managment.System.installation.mapper.InstallationRequestMapper;
import com.evms.Ev.managment.System.installation.repository.InstallationRequestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InstallationTracking {
    private final CustomerInstallationService customers;
    private final CompanyInstallationService companies;
    private final JdbcTemplate db;
    private final PaymentBalances balances;
    private final InstallationRequestRepository requests;

    public record AdminTimeline(long requestId, InstallationStatus currentStatus, List<Event> events) {}

    @Transactional
    public AdminTimeline adminTimeline(Jwt jwt, long id) {
        if (!"ADMIN".equals(jwt.getClaimAsString("accountType"))) {
            throw new AccessDeniedException("Administrator required");
        }
        var request = requests.findById(id).map(InstallationRequestMapper::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var events = new ArrayList<Event>();
        history(request, billing(id), events);
        events.sort(Comparator.comparing(Event::occurredAt));
        db.update("INSERT INTO admin_timeline_access(admin_id,request_id) VALUES (?,?)",
                jwt.<Number>getClaim("accountId").longValue(), id);
        return new AdminTimeline(id, request.status(), List.copyOf(events));
    }

    public record Event(String type, Instant occurredAt, Integer attemptNumber, Integer reportVersion) {}
    public record Timeline(Progress progress, List<Event> events) {}
    public record Progress(long requestId, InstallationStatus currentStatus, String currentMilestone,
            Integer completionPercentage, String nextAction, int attemptNumber, ScheduleResponse schedule,
            String reportStatus, LocalDate invoiceIssueDate, String paymentStatus) {}

    private record Stage(String name, Integer percent, String customer, String company) {}
    private record Billing(long id, LocalDate issued, String status) {}

    public Progress progress(Jwt jwt, long id) {
        return load(jwt, id, null);
    }

    public Timeline timeline(Jwt jwt, long id) {
        var events = new ArrayList<Event>();
        var progress = load(jwt, id, events);
        events.sort(Comparator.comparing(Event::occurredAt));
        return new Timeline(progress, List.copyOf(events));
    }

    private Progress load(Jwt jwt, long id, List<Event> events) {
        long account = jwt.<Number>getClaim("accountId").longValue();
        boolean customer = switch (jwt.getClaimAsString("accountType")) {
            case "CUSTOMER" -> true;
            case "EV_COMPANY" -> false;
            default -> throw new AccessDeniedException("Tracking unavailable");
        };
        var request = customer ? customers.get(account, id) : companies.get(account, id);
        String report = db.queryForList("""
                SELECT confirmation_status FROM installation_completion_reports
                WHERE request_id=? ORDER BY report_version DESC LIMIT 1
                """, String.class, id).stream().findFirst().orElse(null);
        var invoice = billing(id);
        if (events != null) history(request, invoice, events);
        var stage = stage(request, report);
        String action = customer ? stage.customer() : stage.company();
        if ("CONFIRMED".equals(report)) {
            if (invoice == null) action = customer ? "WAIT_FOR_INVOICE" : "ISSUE_INVOICE";
            else action = switch (invoice.status()) {
                case "PAID" -> "NONE";
                case "OVERPAID" -> "REVIEW_BALANCE";
                default -> customer ? "REVIEW_INVOICE" : "REVIEW_RECEIVABLE";
            };
        }
        return new Progress(id, request.status(), stage.name(), stage.percent(), action,
                request.attemptNumber(), request.schedule(), report,
                invoice == null ? null : invoice.issued(), invoice == null ? null : invoice.status());
    }

    private Billing billing(long id) {
        return db.query("""
                SELECT i.invoice_id,i.issue_date,SUM(x.amount) AS total
                FROM invoices i JOIN invoice_items x ON x.invoice_id=i.invoice_id
                WHERE i.request_id=? AND i.purpose='INSTALLATION' AND i.issue_date IS NOT NULL AND i.cancelled_at_utc IS NULL
                GROUP BY i.invoice_id,i.issue_date
                """, (rs,n) -> {
            long invoice = rs.getLong(1);
            return new Billing(invoice, rs.getObject(2, LocalDate.class),
                    balances.forInvoice(invoice).status(rs.getBigDecimal(3)));
        }, id).stream().findFirst().orElse(null);
    }

    private Stage stage(InstallationRequestResponse r, String report) {
        return switch (r.status()) {
            case CANCELLED, REJECTED -> new Stage(r.status().name(), null, "NONE", "NONE");
            case PENDING -> new Stage("REQUEST_CREATED", 10, "WAIT_FOR_REVIEW", "REVIEW_REQUEST");
            case ACCEPTED -> r.quotation() == null
                    ? new Stage("ACCEPTED", 20, "WAIT_FOR_QUOTATION", "ISSUE_QUOTATION")
                    : switch (r.quotation().status()) {
                        case ISSUED -> new Stage("QUOTATION_ISSUED", 30, "REVIEW_QUOTATION", "WAIT_FOR_DECISION");
                        case REJECTED -> new Stage("QUOTATION_REJECTED", null, "NONE", "NONE");
                        case APPROVED -> new Stage("QUOTATION_APPROVED", 40, "WAIT_FOR_SCHEDULE", "SCHEDULE_VISIT");
                    };
            case MISSED, FAILED -> new Stage(r.status().name(), 40, "WAIT_FOR_RESCHEDULE", "RESCHEDULE_VISIT");
            case SCHEDULED -> r.schedule() == null || r.schedule().technicianId() == null
                    ? new Stage("SCHEDULED", 50, "WAIT_FOR_VISIT", "ASSIGN_TECHNICIAN")
                    : new Stage("TECHNICIAN_ASSIGNED", 60, "WAIT_FOR_VISIT", "START_VISIT");
            case IN_PROGRESS -> new Stage("IN_PROGRESS", 75, "WAIT_FOR_COMPLETION", "COMPLETE_VISIT");
            case COMPLETED -> switch (report == null ? "" : report) {
                case "CONFIRMED" -> new Stage("REPORT_CONFIRMED", 100, "NONE", "NONE");
                case "CORRECTION_REQUESTED" -> new Stage(report, 90, "WAIT_FOR_CORRECTION", "CORRECT_REPORT");
                case "PENDING_CONFIRMATION" -> new Stage("REPORT_SUBMITTED", 95, "REVIEW_REPORT", "WAIT_FOR_CONFIRMATION");
                default -> new Stage("VISIT_COMPLETED", 85, "WAIT_FOR_REPORT", "SUBMIT_REPORT");
            };
        };
    }

    private static void local(List<Event> events, String type, LocalDateTime at) {
        if (at != null) events.add(new Event(type, at.atZone(ZoneId.systemDefault()).toInstant(), null, null));
    }

    private static void utc(List<Event> events, String type, LocalDateTime at, Integer attempt, Integer version) {
        if (at != null) events.add(new Event(type, at.toInstant(ZoneOffset.UTC), attempt, version));
    }

    private void history(InstallationRequestResponse r, Billing bill, List<Event> events) {
        long id = r.requestId();
        local(events, "REQUEST_CREATED", r.createdAt());
        local(events, "ACCEPTED", r.acceptedAt());
        local(events, "REJECTED", r.rejectedAt());
        local(events, "CANCELLED", r.cancelledAt());
        if (r.quotation() != null) {
            local(events, "QUOTATION_ISSUED", r.quotation().quotedAt());
            local(events, "QUOTATION_" + r.quotation().status(), r.quotation().decidedAt());
        }
        // Only use outbox timestamps for changes without a dedicated domain timestamp.
        db.query("""
                SELECT event_type,occurred_at FROM notification_outbox
                WHERE reference_type='INSTALLATION' AND reference_id=?
                AND event_type IN ('SCHEDULE_UPDATED','TECHNICIAN_ASSIGNED','TECHNICIAN_UNASSIGNED')
                ORDER BY occurred_at,event_id
                """, rs -> {
            utc(events, rs.getString(1), rs.getObject(2, LocalDateTime.class), null, null);
        }, id);
        db.query("""
                SELECT attempt_number,started_at_utc,ended_at_utc,outcome FROM installation_attempts
                WHERE request_id=? ORDER BY attempt_number
                """, rs -> {
            int number = rs.getInt(1);
            utc(events, "VISIT_STARTED", rs.getObject(2, LocalDateTime.class), number, null);
            utc(events, "VISIT_" + rs.getString(4), rs.getObject(3, LocalDateTime.class), number, null);
        }, id);
        if (r.startedAt() != null && events.stream().noneMatch(e -> Integer.valueOf(r.attemptNumber()).equals(e.attemptNumber())))
            events.add(new Event("VISIT_STARTED", r.startedAt().toInstant(), r.attemptNumber(), null));
        if (r.completedAt() != null && events.stream().noneMatch(e -> e.type().equals("VISIT_COMPLETED")))
            events.add(new Event("VISIT_COMPLETED", r.completedAt().toInstant(), r.attemptNumber(), null));
        db.query("""
                SELECT report_version,submitted_at_utc,confirmed_at_utc,correction_requested_at_utc
                FROM installation_completion_reports WHERE request_id=? ORDER BY report_version
                """, rs -> {
            int version = rs.getInt(1);
            utc(events, "REPORT_SUBMITTED", rs.getObject(2, LocalDateTime.class), null, version);
            utc(events, "REPORT_CONFIRMED", rs.getObject(3, LocalDateTime.class), null, version);
            utc(events, "CORRECTION_REQUESTED", rs.getObject(4, LocalDateTime.class), null, version);
        }, id);
        if (bill != null) db.query("""
                SELECT 'INVOICE_ISSUED',occurred_at FROM notification_outbox
                WHERE reference_type='INVOICE' AND reference_id=? AND event_type='INVOICE_ISSUED'
                UNION ALL
                SELECT 'PAYMENT_CAPTURED',p.captured_at FROM payments p JOIN payment_orders o
                ON p.gateway_order_id=o.gateway_order_id WHERE o.invoice_id=? AND p.state='CAPTURED'
                UNION ALL
                SELECT 'REFUND_PROCESSED',f.processed_at FROM refunds f JOIN payments p ON f.payment_id=p.payment_id
                JOIN payment_orders o ON p.gateway_order_id=o.gateway_order_id
                WHERE o.invoice_id=? AND p.state='CAPTURED' AND f.state='PROCESSED'
                ORDER BY 2,1
                """, rs -> {
            utc(events, rs.getString(1), rs.getObject(2, LocalDateTime.class), null, null);
        }, bill.id(), bill.id(), bill.id());
    }
}
