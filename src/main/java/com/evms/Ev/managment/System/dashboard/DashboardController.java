package com.evms.Ev.managment.System.dashboard;

import com.evms.Ev.managment.System.installation.tracking.InstallationTracking;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class DashboardController {
    private static final String OVERDUE = "first_responded_at IS NULL AND first_response_due_at<=UTC_TIMESTAMP(6)"
            + " AND status NOT IN ('CLOSED','RESOLVED')";
    private final JdbcTemplate db;
    private final InstallationTracking tracking;

    public record Work(long activeRequests, long pendingRequests, long quotationsAwaitingDecision,
            long upcomingVisits, long unassignedVisits, long failedVisits, long missedVisits,
            long reportsAwaitingConfirmation, long correctionsRequested) {}
    public record Visit(long requestId, Instant startsAt, boolean technicianAssigned) {}
    public record Receivables(long outstandingInvoices, BigDecimal outstandingInr) {}
    public record Dashboard(Work work, List<Visit> nextVisits, Receivables billing, long unreadNotifications,
            long openTickets, long escalatedTickets, long resolvedTickets, long overdueTickets, long activeChargers,
            Coverage warranties, java.util.Map<String,Object> claims) {}
    public record AdminDashboard(Work work, long pendingVerifications, long openPaymentCases,
            long escalatedCases, long orderExceptions, long refundExceptions, long unreadNotifications,
            long openTickets, long escalatedTickets, long criticalTickets, long overdueTickets, long activeChargers,
            Coverage warranties, java.util.Map<String,Object> claims) {}

    public record Coverage(long active,long expiringWithin30Days,long expired) {}

    private java.util.Map<String,Object> claims(String scope,Object... args) {
        var result=db.queryForMap("""
                SELECT COUNT(IF(status NOT IN ('CLOSED','CANCELLED','RESOLVED','REJECTED'),1,NULL)) AS openClaims,
                  COUNT(IF(status IN ('SUBMITTED','TRIAGED','INSPECTION_PAID','SERVICE_PAID'),1,NULL)) AS awaitingCompany,
                  COUNT(IF(status='INFORMATION_REQUIRED',1,NULL)) AS awaitingCustomer,
                  COUNT(IF(status LIKE 'INSPECTION%%',1,NULL)) AS inspections,
                  COUNT(IF(due_at<UTC_TIMESTAMP(6),1,NULL)) AS overdue,
                  COUNT(IF(decision IN ('FULLY_COVERED','PARTIALLY_COVERED'),1,NULL)) AS approved,
                  COUNT(IF(decision='EXCLUDED',1,NULL)) AS rejected,
                  COUNT(IF(status IN ('CUSTOMER_DISPUTED','ADMIN_REVIEW'),1,NULL)) AS disputes,
                  COUNT(successor_asset) AS replacements,
                  AVG(TIMESTAMPDIFF(SECOND,created_at,resolved_at)) AS averageResolutionSeconds,
                  COALESCE(SUM(IF(accepted,payable,0)),0) AS acceptedPaise
                FROM warranty_claims c WHERE %s
                """.formatted(scope),args);
        if (!scope.contains("customer_id")) {
            result.putAll(db.queryForMap("""
                    SELECT COALESCE(SUM(net-fee),0) AS companyPaise,COALESCE(SUM(fee),0) AS platformPaise FROM (
                      SELECT captured-refunded AS net,ROUND((captured-refunded)*commission_bps/10000,0) AS fee
                      FROM claim_charges JOIN warranty_claims c ON c.id=claim_id WHERE %s
                    ) revenue
                    """.formatted(scope),args));
            result.putAll(db.queryForMap("""
                    SELECT COALESCE(SUM(parts_paise+labour_paise),0) AS repairCostPaise
                    FROM warranty_claim_history JOIN warranty_claims c ON c.id=claim_id
                    WHERE action_name='service-complete' AND %s
                    """.formatted(scope),args));
        }
        return result;
    }

    private Coverage coverage(String scope,Object... args) {
        return db.queryForObject("""
                SELECT COUNT(CASE WHEN coverage_status='ACTIVE' THEN 1 END),
                       COUNT(CASE WHEN coverage_status='ACTIVE' AND expires_on<=UTC_DATE()+INTERVAL 30 DAY THEN 1 END),
                       COUNT(CASE WHEN coverage_status='EXPIRED' THEN 1 END)
                FROM warranty_details WHERE %s
                """.formatted(scope),(rs,n)->new Coverage(rs.getLong(1),rs.getLong(2),rs.getLong(3)),args);
    }

    @GetMapping("/api/customers/dashboard")
    @Transactional(readOnly = true)
    public Dashboard customer(@AuthenticationPrincipal Jwt jwt) {
        return owned(jwt, "customer_id");
    }

    @GetMapping("/api/companies/dashboard")
    @Transactional(readOnly = true)
    public Dashboard company(@AuthenticationPrincipal Jwt jwt) {
        return owned(jwt, "company_id");
    }

    @GetMapping("/api/admins/dashboard")
    @Transactional(readOnly = true)
    public AdminDashboard admin(@AuthenticationPrincipal Jwt jwt) {
        return new AdminDashboard(work("TRUE"),
                count("SELECT COUNT(*) FROM ev_companies WHERE verification_status='PENDING'"),
                count("SELECT COUNT(*) FROM payment_cases WHERE status<>'RESOLVED'"),
                count("SELECT COUNT(*) FROM payment_cases WHERE status='ESCALATED'"),
                count("SELECT COUNT(*) FROM payment_review_queue WHERE kind='ORDER'"),
                count("SELECT COUNT(*) FROM payment_review_queue WHERE kind='REFUND'"), unread(jwt),
                count("SELECT COUNT(*) FROM support_tickets WHERE status NOT IN ('CLOSED','RESOLVED')"),
                count("SELECT COUNT(*) FROM support_tickets WHERE status='ESCALATED'"),
                count("SELECT COUNT(*) FROM support_tickets WHERE priority='CRITICAL' AND status NOT IN ('CLOSED','RESOLVED')"),
                count("SELECT COUNT(*) FROM support_tickets WHERE " + OVERDUE),
                count("SELECT COUNT(*) FROM installed_chargers WHERE status='ACTIVE'"),coverage("TRUE"),claims("TRUE"));
    }

    @GetMapping("/api/admins/installation-requests/{id}/timeline")
    public InstallationTracking.AdminTimeline timeline(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return tracking.adminTimeline(jwt, id);
    }

    // Only the two fixed column names above enter SQL. Account IDs are bound from validated JWTs.
    private Dashboard owned(Jwt jwt, String column) {
        long id = jwt.<Number>getClaim("accountId").longValue();
        var work = work("r." + column + "=?", id);
        var visits = db.query("""
                SELECT request_id,starts_at_utc,technician_id IS NOT NULL FROM installation_requests
                WHERE %s=? AND status='SCHEDULED' AND starts_at_utc>=UTC_TIMESTAMP(6)
                ORDER BY starts_at_utc,request_id LIMIT 5
                """.formatted(column), (rs,n) -> new Visit(rs.getLong(1),
                rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC), rs.getBoolean(3)), id);
        var billing = db.queryForObject("""
                SELECT COUNT(*),COALESCE(SUM(balance),0) FROM (
                    SELECT i.invoice_id,SUM(x.amount) -
                        (COALESCE(t.captured_paise,0)-COALESCE(t.refunded_paise,0))/100 AS balance
                    FROM invoices i JOIN invoice_items x ON x.invoice_id=i.invoice_id
                    LEFT JOIN invoice_payment_totals t ON t.invoice_id=i.invoice_id
                    WHERE i.%s=? AND i.issue_date IS NOT NULL AND i.cancelled_at_utc IS NULL AND NOT i.collection_closed
                    GROUP BY i.invoice_id,t.captured_paise,t.refunded_paise
                    HAVING balance>0
                ) due_invoices
                """.formatted(column), (rs,n) -> new Receivables(rs.getLong(1), rs.getBigDecimal(2).setScale(2)), id);
        String tickets = "SELECT COUNT(*) FROM support_tickets WHERE " + column + "=? AND "
                + (column.equals("company_id") ? "category NOT IN ('PAYMENT','REFUND','COMPANY_COMPLAINT') AND " : "");
        return new Dashboard(work, visits, billing, unread(jwt),
                count(tickets + "status NOT IN ('CLOSED','RESOLVED')", id),
                count(tickets + "status='ESCALATED'", id),
                count(tickets + "status='RESOLVED'", id),
                count(tickets + OVERDUE, id),
                count("SELECT COUNT(*) FROM installed_chargers a JOIN installation_requests r USING(request_id)"
                        + " WHERE a.status='ACTIVE' AND r." + column + "=?", id),coverage(column+"=?",id),
                column.equals("company_id") && count("SELECT COUNT(*) FROM ev_companies WHERE company_id=? AND verification_status='VERIFIED'",id)==0
                    ? java.util.Map.of() : claims("c."+column+"=?",id));
    }

    private Work work(String scope, Object... args) {
        return db.queryForObject("""
                SELECT COUNT(CASE WHEN r.status NOT IN ('COMPLETED','CANCELLED','REJECTED')
                            AND COALESCE(r.quotation_status,'')<>'REJECTED' THEN 1 END),
                       COUNT(CASE WHEN r.status='PENDING' THEN 1 END),
                       COUNT(CASE WHEN r.status='ACCEPTED' AND r.quotation_status='ISSUED' THEN 1 END),
                       COUNT(CASE WHEN r.status='SCHEDULED' AND r.starts_at_utc>=UTC_TIMESTAMP(6) THEN 1 END),
                       COUNT(CASE WHEN r.status='SCHEDULED' AND r.technician_id IS NULL THEN 1 END),
                       COUNT(CASE WHEN r.status='FAILED' THEN 1 END),
                       COUNT(CASE WHEN r.status='MISSED' THEN 1 END),
                       COUNT(CASE WHEN c.confirmation_status='PENDING_CONFIRMATION' THEN 1 END),
                       COUNT(CASE WHEN c.confirmation_status='CORRECTION_REQUESTED' THEN 1 END)
                FROM installation_requests r LEFT JOIN installation_completion_reports c
                  ON c.request_id=r.request_id AND c.report_version=(
                    SELECT MAX(v.report_version) FROM installation_completion_reports v WHERE v.request_id=r.request_id)
                WHERE %s
                """.formatted(scope), (rs,n) -> new Work(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                rs.getLong(4), rs.getLong(5), rs.getLong(6), rs.getLong(7), rs.getLong(8), rs.getLong(9)), args);
    }

    private long unread(Jwt jwt) {
        return count("SELECT COUNT(*) FROM notifications WHERE recipient=? AND read_at IS NULL", jwt.getSubject());
    }

    private long count(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }
}
