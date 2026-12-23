package com.evms.Ev.managment.System.payment;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.evms.Ev.managment.System.payment.PaymentLedger.OrderRow;
import com.evms.Ev.managment.System.payment.PaymentLedger.RefundRow;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
class PaymentReconciliation {
    private final JdbcClient jdbc;
    private final PaymentGateway gateway;
    private final PaymentLedger ledger;
    private final PaymentService service;

    @Scheduled(fixedDelay = 60000)
    void reconcile() {
        if (!gateway.enabled()) {
            return;
        }
        var refunds = jdbc.sql("""
                SELECT * FROM refunds WHERE state IN ('REQUESTED','PENDING') AND check_after<=UTC_TIMESTAMP(6)
                ORDER BY check_after LIMIT 20
                """).query(RefundRow.class).list();
        for (var row : refunds) {
            check(true, row.receipt(), row.state(), () -> reconcileRefund(row));
        }
        var orders = jdbc.sql("""
                SELECT * FROM payment_orders WHERE state IN ('CREATING','OPEN') AND check_after<=UTC_TIMESTAMP(6)
                ORDER BY check_after LIMIT 20
                """).query(OrderRow.class).list();
        for (var row : orders) {
            check(false, row.receipt(), row.state(), () -> reconcileOrder(row));
        }
    }

    private void check(boolean refund, String receipt, String state, java.util.function.Supplier<String> action) {
        String table = refund ? "refunds" : "payment_orders";
        String update = "UPDATE " + table + " SET ";
        try {
            long generation = jdbc.sql("SELECT check_count FROM " + table + " WHERE receipt=?")
                    .param(receipt).query(Long.class).single();
            int claimed = jdbc.sql(update + """
                    check_after=UTC_TIMESTAMP(6) + INTERVAL 5 MINUTE,
                    last_checked_at=UTC_TIMESTAMP(6), check_count=check_count+1
                    WHERE receipt=? AND state=? AND check_count=? AND check_after<=UTC_TIMESTAMP(6)
                    """).params(receipt, state, generation).update();
            if (claimed == 0) {
                return;
            }
            String failure;
            try {
                failure = action.get();
            } catch (org.springframework.web.server.ResponseStatusException ex) {
                failure = switch (ex.getStatusCode().value()) {
                    case 409, 502 -> "GATEWAY_MISMATCH";
                    case 422 -> "GATEWAY_REJECTED";
                    default -> "GATEWAY_UNAVAILABLE";
                };
            } catch (RuntimeException ex) {
                failure = "PROCESSING_ERROR";
            }
            // A webhook or a later lease may already have advanced the record.
            jdbc.sql(update + """
                    last_failure=?, failure_count=IF(? IS NULL,0,failure_count+1),
                    check_after=TIMESTAMPADD(MINUTE, CASE
                        WHEN ? = 'MERCHANT_REVIEW' THEN 1440
                        WHEN failure_count >= 5 THEN 60
                        WHEN failure_count >= 2 THEN 15 ELSE 5 END, UTC_TIMESTAMP(6))
                    WHERE receipt=? AND state=? AND check_count=?
                    """).params(failure, failure, failure, receipt, state, generation + 1).update();
        } catch (RuntimeException ex) {
            log.warn("Reconciliation deferred for {} ({})", receipt, ex.getClass().getSimpleName());
        }
    }

    private String reconcileRefund(RefundRow row) {
        boolean recent = jdbc.sql("""
                SELECT created_at > UTC_TIMESTAMP(6) - INTERVAL 23 HOUR FROM refunds WHERE receipt=?
                """).param(row.receipt()).query(Boolean.class).single();
        if (row.gatewayRefundId() != null) {
            var result = ledger.recordRefund(gateway.fetchRefund(row.gatewayRefundId()), row);
            return !recent && "PENDING".equals(result.state()) ? "PENDING_TOO_LONG" : null;
        }
        if (!recent) {
            return "MERCHANT_REVIEW";
        }
        service.submitRefund(row);
        return null;
    }

    private String reconcileOrder(OrderRow row) {
        if (row.gatewayOrderId() == null) {
            var found = gateway.findOrder(row.receipt());
            if (found.isEmpty()) {
                return "ORDER_NOT_FOUND";
            }
            ledger.openOrder(row, found.get());
        } else {
            gateway.attempts(row.gatewayOrderId()).forEach(ledger::recordPayment);
        }
        return null;
    }
}
