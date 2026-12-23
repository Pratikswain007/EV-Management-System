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
            try {
                reconcileRefund(row);
            } catch (RuntimeException ex) {
                log.warn("Refund reconciliation deferred for {} ({})", row.receipt(), ex.getClass().getSimpleName());
            }
        }
        var orders = jdbc.sql("""
                SELECT * FROM payment_orders WHERE state IN ('CREATING','OPEN') AND check_after<=UTC_TIMESTAMP(6)
                ORDER BY check_after LIMIT 20
                """).query(OrderRow.class).list();
        for (var row : orders) {
            try {
                reconcileOrder(row);
            } catch (RuntimeException ex) {
                log.warn("Order reconciliation deferred for {} ({})", row.receipt(), ex.getClass().getSimpleName());
            }
        }
    }

    private void reconcileRefund(RefundRow row) {
        // Conditional leases prevent multiple app instances dispatching the same work.
        if (jdbc.sql("""
                UPDATE refunds SET check_after=UTC_TIMESTAMP(6) + INTERVAL 5 MINUTE
                WHERE receipt=? AND state=? AND check_after<=UTC_TIMESTAMP(6)
                """).params(row.receipt(), row.state()).update() == 0) {
            return;
        }
        if (row.gatewayRefundId() != null) {
            ledger.recordRefund(gateway.fetchRefund(row.gatewayRefundId()), row);
        } else {
            // Do not resubmit an ambiguous old transfer after the provider's retry window.
            boolean recent = jdbc.sql("""
                    SELECT created_at > UTC_TIMESTAMP(6) - INTERVAL 23 HOUR FROM refunds WHERE receipt=?
                    """).param(row.receipt()).query(Boolean.class).single();
            if (recent) {
                service.submitRefund(row);
            } else {
                log.error("Unconfirmed refund {} requires merchant review", row.receipt());
            }
        }
    }

    private void reconcileOrder(OrderRow row) {
        if (jdbc.sql("""
                UPDATE payment_orders SET check_after=UTC_TIMESTAMP(6) + INTERVAL 5 MINUTE
                WHERE receipt=? AND state=? AND check_after<=UTC_TIMESTAMP(6)
                """).params(row.receipt(), row.state()).update() == 0) {
            return;
        }
        if (row.gatewayOrderId() == null) {
            // A timed-out create may already exist remotely. Never issue a second order blindly.
            gateway.findOrder(row.receipt()).ifPresentOrElse(order -> ledger.openOrder(row, order),
                    () -> log.warn("Order {} not found at gateway. Check merchant records.", row.receipt()));
        } else {
            gateway.attempts(row.gatewayOrderId()).forEach(ledger::recordPayment);
        }
    }
}
