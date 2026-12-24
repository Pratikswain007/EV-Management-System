package com.evms.Ev.managment.System.payment;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
class PaymentCaseWorker {
    private final JdbcClient jdbc;
    private final PaymentCases cases;
    private final PaymentGateway gateway;
    private final PaymentLedger ledger;

    @Scheduled(fixedDelay = 30000)
    void process() {
        var resolved = jdbc.sql("""
                SELECT case_id FROM payment_cases c WHERE closed_at IS NULL AND (
                  (kind='ORDER' AND EXISTS (SELECT 1 FROM payment_orders o WHERE o.receipt=c.receipt AND o.state='PAID'))
                  OR (kind='REFUND' AND EXISTS (SELECT 1 FROM refunds r WHERE r.receipt=c.receipt
                    AND r.gateway_refund_id IS NOT NULL AND r.state IN ('PROCESSED','FAILED'))))
                ORDER BY case_id LIMIT 50
                """).query(Long.class).list();
        resolved.forEach(cases::close);
        if (!gateway.enabled()) {
            return;
        }
        var due = jdbc.sql("""
                SELECT case_id FROM payment_cases WHERE closed_at IS NULL AND recheck_after<=UTC_TIMESTAMP(6)
                ORDER BY recheck_after,case_id LIMIT 20
                """).query(Long.class).list();
        for (long id : due) {
            var row = cases.lease(id);
            if (row == null) {
                continue;
            }
            String result;
            try {
                result = lookup(row);
            } catch (RuntimeException ex) {
                log.warn("Payment case {} lookup deferred ({})", id, ex.getClass().getSimpleName());
                result = "LOOKUP_FAILED";
            }
            cases.finish(row, result);
            cases.close(id);
        }
    }

    private String lookup(PaymentCases.CaseRow row) {
        if ("REFUND".equals(row.kind())) {
            var refund = jdbc.sql("SELECT * FROM refunds WHERE receipt=?").param(row.receipt())
                    .query(PaymentLedger.RefundRow.class).single();
            Optional<PaymentGateway.Refund> found = refund.gatewayRefundId() == null
                    ? gateway.findRefund(refund.paymentId(), refund.receipt())
                    : Optional.of(gateway.fetchRefund(refund.gatewayRefundId()));
            if (found.isEmpty()) {
                return "REFUND_UNCONFIRMED";
            }
            ledger.recordRefund(found.get(), refund);
        } else {
            var order = jdbc.sql("SELECT * FROM payment_orders WHERE receipt=?").param(row.receipt())
                    .query(PaymentLedger.OrderRow.class).single();
            if (order.gatewayOrderId() == null) {
                var found = gateway.findOrder(order.receipt());
                if (found.isEmpty()) {
                    return "ORDER_UNCONFIRMED";
                }
                order = ledger.openOrder(order, found.get());
            }
            gateway.attempts(order.gatewayOrderId()).forEach(ledger::recordPayment);
        }
        return "LOOKUP_COMPLETED";
    }
}
