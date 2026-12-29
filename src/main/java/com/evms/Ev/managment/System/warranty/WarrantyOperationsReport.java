package com.evms.Ev.managment.System.warranty;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequiredArgsConstructor
class WarrantyOperationsReport {
    private final JdbcClient db;

    @GetMapping({"/api/admins/warranties/settlement-ledger", "/api/companies/warranties/settlement-ledger"})
    List<Map<String, Object>> settlements(@AuthenticationPrincipal Jwt jwt,
                                          @RequestParam(defaultValue = "0") @Min(0) int page) {
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("accountType"));
        long company = jwt.<Number>getClaim("accountId").longValue();
        return db.sql("""
                SELECT i.invoice_id,i.invoice_number,i.company_id,i.purpose,i.claim_id,i.warranty_request_id,
                       i.issue_date,i.commission_bps,t.captured_paise,t.refunded_paise,
                       t.captured_paise-t.refunded_paise AS net_paise,
                       ROUND((t.captured_paise-t.refunded_paise)*i.commission_bps/10000,0) AS commission_paise,
                       t.captured_paise-t.refunded_paise-
                           ROUND((t.captured_paise-t.refunded_paise)*i.commission_bps/10000,0) AS company_paise,
                       EXISTS(SELECT 1 FROM payment_orders o JOIN payments p USING(gateway_order_id)
                         JOIN refunds f USING(payment_id)
                         WHERE o.invoice_id=i.invoice_id AND f.state IN ('REQUESTED','PENDING')) AS refund_pending
                FROM invoices i JOIN invoice_payment_totals t USING(invoice_id)
                WHERE (? OR i.company_id=?) AND (i.claim_id IS NOT NULL OR i.warranty_request_id IS NOT NULL)
                ORDER BY i.invoice_id DESC LIMIT 50 OFFSET ?
                """).params(admin,company,50L*page).query().listOfRows();
    }

    record Report(List<Map<String, Object>> claimsByModel, List<Map<String, Object>> claimsByCompany,
                  List<Map<String, Object>> serviceCosts, List<Map<String, Object>> sales,
                  List<Map<String, Object>> revenue, List<Map<String, Object>> expiries,
                  List<Map<String, Object>> repeatedFailures) {}

    @GetMapping({"/api/admins/warranties/operations-report", "/api/companies/warranties/operations-report"})
    Report report(@AuthenticationPrincipal Jwt jwt, @RequestParam LocalDate from,
                  @RequestParam LocalDate through) {
        if (through.isBefore(from) || through.isAfter(from.plusYears(1)) || through.getYear() >= 9999) {
            throw new ResponseStatusException(BAD_REQUEST, "Choose a reporting period of up to one year");
        }
        var end = through.plusDays(1);
        boolean admin = "ADMIN".equals(jwt.getClaimAsString("accountType"));
        long company = jwt.<Number>getClaim("accountId").longValue();
        String claimCounts = """
                COUNT(*) AS claims, COUNT(c.resolved_at) AS resolved,
                AVG(TIMESTAMPDIFF(SECOND,c.created_at,c.resolved_at))/3600.0 AS average_resolution_hours,
                SUM(c.successor_asset IS NOT NULL) AS replacements
                """;
        var models = rows("SELECT a.manufacturer,a.model," + claimCounts + """
                FROM warranty_claims c JOIN installed_chargers a ON a.asset_id=c.asset_id
                WHERE c.created_at>=? AND c.created_at<? AND (? OR c.company_id=?)
                GROUP BY a.manufacturer,a.model ORDER BY claims DESC,a.manufacturer,a.model
                """, from, end, admin, company);
        var companies = rows("SELECT c.company_id," + claimCounts + """
                FROM warranty_claims c WHERE c.created_at>=? AND c.created_at<? AND (? OR c.company_id=?)
                GROUP BY c.company_id ORDER BY claims DESC,c.company_id
                """, from, end, admin, company);
        var costs = rows("""
                SELECT h.action_name, COUNT(*) AS completed_events,
                       SUM(h.parts_paise) AS parts_paise, SUM(h.labour_paise) AS labour_paise
                FROM warranty_claim_history h JOIN warranty_claims c ON c.id=h.claim_id
                WHERE h.occurred_at>=? AND h.occurred_at<? AND (? OR c.company_id=?)
                AND h.action_name IN ('service-complete','finalize-replacement')
                GROUP BY h.action_name ORDER BY h.action_name
                """, from, end, admin, company);
        var sales = rows("""
                SELECT kind, COUNT(*) AS requests, SUM(successor_id IS NOT NULL) AS issued
                FROM warranty_requests WHERE created_at>=? AND created_at<? AND (? OR company_id=?)
                GROUP BY kind ORDER BY kind
                """, from, end, admin, company);
        var revenue = rows("""
                SELECT i.company_id,i.purpose, SUM(t.captured_paise) AS captured_paise,
                       SUM(t.refunded_paise) AS refunded_paise,
                       SUM(ROUND((t.captured_paise-t.refunded_paise)*i.commission_bps/10000,0)) AS commission_paise,
                       SUM(t.captured_paise-t.refunded_paise-
                           ROUND((t.captured_paise-t.refunded_paise)*i.commission_bps/10000,0)) AS company_paise
                FROM invoices i JOIN invoice_payment_totals t USING(invoice_id)
                WHERE i.issue_date>=? AND i.issue_date<? AND (? OR i.company_id=?)
                  AND (i.claim_id IS NOT NULL OR i.warranty_request_id IS NOT NULL)
                GROUP BY i.company_id,i.purpose ORDER BY i.company_id,i.purpose
                """, from, end, admin, company);
        var expiries = rows("""
                SELECT company_id,coverage_status,COUNT(*) AS warranties
                FROM warranty_details WHERE expires_on>=? AND expires_on<? AND (? OR company_id=?)
                GROUP BY company_id,coverage_status ORDER BY company_id,coverage_status
                """, from, end, admin, company);
        var repeatedFailures = rows("""
                SELECT c.company_id,c.asset_id,c.component,COUNT(*) AS reported_incidents
                FROM warranty_claims c
                WHERE c.incident_date>=? AND c.incident_date<? AND (? OR c.company_id=?)
                GROUP BY c.company_id,c.asset_id,c.component
                HAVING COUNT(*)>1 ORDER BY reported_incidents DESC,c.company_id,c.asset_id,c.component
                """, from, end, admin, company);
        return new Report(models, companies, costs, sales, revenue, expiries, repeatedFailures);
    }

    private List<Map<String, Object>> rows(String sql, LocalDate from, LocalDate end,
                                          boolean admin, long company) {
        return db.sql(sql).params(from, end, admin, company).query().listOfRows();
    }
}
