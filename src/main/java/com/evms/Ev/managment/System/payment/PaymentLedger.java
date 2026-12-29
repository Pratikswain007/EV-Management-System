package com.evms.Ev.managment.System.payment;

import com.evms.Ev.managment.System.warranty.WarrantySales;
import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.evms.Ev.managment.System.installation.service.CompanyInstallationAccess;

import lombok.RequiredArgsConstructor;

/** Serialize financial writes on the owning invoice. Never call the gateway inside this transaction. */
@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
class PaymentLedger {
    private final JdbcClient jdbc;
    private final WarrantySales sales;
    private record Purchase(long warrantyRequestId,String purpose) {}

    boolean emiAvailable(long invoice) {
        return jdbc.sql("SELECT purpose IN ('EXTENSION','RENEWAL') FROM invoices WHERE invoice_id=?")
                .param(invoice).query(Boolean.class).single();
    }

    private final PaymentBalances balances;
    private final CompanyInstallationAccess access;

    record OrderRow(String receipt, long invoiceId, String gatewayOrderId, long amountPaise, String state) {}
    record RefundRow(String receipt, String paymentId, String gatewayRefundId, long amountPaise, String state) {}

    OrderRow reserveOrder(long customer, long invoice, String key, String receipt) {
        jdbc.sql("""
                SELECT warranty_request_id,purpose FROM invoices
                WHERE invoice_id=? AND customer_id=? AND warranty_request_id IS NOT NULL
                """).params(invoice,customer).query(Purchase.class).optional()
                .ifPresent(p->sales.checkout(p.warrantyRequestId,p.purpose));
        jdbc.sql("""
                SELECT invoice_id FROM invoices WHERE invoice_id=? AND customer_id=?
                AND issue_date IS NOT NULL AND NOT collection_closed
                AND (claim_id IS NULL OR EXISTS (SELECT 1 FROM warranty_claims c WHERE c.id=invoices.claim_id
                    AND c.status=IF(invoices.purpose='CLAIM_INSPECTION','INSPECTION_PAYMENT_PENDING','SERVICE_PAYMENT_PENDING')))
                AND (warranty_request_id IS NULL OR NOT EXISTS(
                    SELECT 1 FROM payment_orders o WHERE o.invoice_id=invoices.invoice_id AND o.state='PAID'))
                FOR UPDATE
                """).params(invoice, customer).query(Long.class).optional().orElseThrow(PaymentLedger::missing);
        var previous = jdbc.sql("SELECT * FROM payment_orders WHERE invoice_id=? AND request_key=?")
                .params(invoice, key).query(OrderRow.class).optional();
        if (previous.isPresent()) {
            return previous.get();
        }
        BigDecimal total = jdbc.sql("SELECT SUM(amount) FROM invoice_items WHERE invoice_id=?")
                .param(invoice).query(BigDecimal.class).single();
        long amount = balances.forInvoice(invoice).outstanding(total).movePointRight(2).longValueExact();
        if (amount == 0) {
            throw conflict("This invoice has no outstanding balance.");
        }
        var existing = jdbc.sql("SELECT * FROM payment_orders WHERE active_invoice=?")
                .param(invoice).query(OrderRow.class).optional();
        if (existing.isPresent()) {
            // A later refund can increase the outstanding amount. Finish the original order first.
            return existing.get();
        }
        jdbc.sql("""
                INSERT INTO payment_orders (receipt, invoice_id, request_key, amount_paise, state, check_after)
                VALUES (?, ?, ?, ?, 'CREATING', UTC_TIMESTAMP(6) + INTERVAL 1 MINUTE)
                """).params(receipt, invoice, key, amount).update();
        return new OrderRow(receipt, invoice, null, amount, "CREATING");
    }

    OrderRow openOrder(OrderRow local, PaymentGateway.Order result) {
        if (!local.receipt().equals(result.receipt()) || local.amountPaise() != result.amount()) {
            throw conflict("Order receipt or amount does not match.");
        }
        jdbc.sql("""
                UPDATE payment_orders SET gateway_order_id=?, state='OPEN', last_failure=NULL, failure_count=0
                WHERE receipt=? AND state='CREATING'
                """).params(result.id(), local.receipt()).update();
        var saved = jdbc.sql("SELECT * FROM payment_orders WHERE receipt=?")
                .param(local.receipt()).query(OrderRow.class).single();
        if (!result.id().equals(saved.gatewayOrderId())) {
            throw conflict("Conflicting gateway order.");
        }
        return saved;
    }

    void rejectOrder(String receipt) {
        jdbc.sql("UPDATE payment_orders SET state='REJECTED' WHERE receipt=? AND state='CREATING'")
                .param(receipt).update();
    }

    void recordPayment(PaymentGateway.Attempt attempt) {
        var order = jdbc.sql("""
                SELECT o.* FROM payment_orders o JOIN invoices i ON i.invoice_id=o.invoice_id
                WHERE o.gateway_order_id=? FOR UPDATE
                """).param(attempt.orderId()).query(OrderRow.class).optional()
                .orElseThrow(() -> pending("Order is not linked yet."));
        if (attempt.amount() != order.amountPaise()) {
            throw conflict("Payment amount does not match the order.");
        }
        if ("PAID".equals(order.state()) && "CAPTURED".equals(attempt.state())
                && jdbc.sql("SELECT COUNT(*) FROM payments WHERE gateway_order_id=? AND state='CAPTURED' AND payment_id<>?")
                        .params(attempt.orderId(), attempt.id()).query(Long.class).single() > 0) {
            throw conflict("A different capture already exists for this order.");
        }
        var previous = jdbc.sql("SELECT gateway_order_id, state FROM payments WHERE payment_id=?")
                .param(attempt.id()).query(PreviousPayment.class).optional();
        if (previous.isPresent()) {
            var saved = previous.get();
            if (!saved.gatewayOrderId().equals(attempt.orderId())) {
                throw conflict("Payment belongs to another order.");
            }
            if (!advances(saved.state(), attempt.state())) {
                return;
            }
        } else {
            jdbc.sql("""
                    INSERT INTO payments (payment_id, gateway_order_id, amount_paise, state)
                    VALUES (?, ?, ?, 'CREATED')
                    """).params(attempt.id(), attempt.orderId(), attempt.amount()).update();
        }
        jdbc.sql("""
                UPDATE payments SET state=?, method=?, failure_code=?,
                captured_at=IF(?='CAPTURED', UTC_TIMESTAMP(6), NULL) WHERE payment_id=?
                """).params(attempt.state(), attempt.method(), attempt.failureCode(), attempt.state(), attempt.id())
                .update();
        if ("CAPTURED".equals(attempt.state())) {
            jdbc.sql("UPDATE payment_orders SET state='PAID' WHERE receipt=?")
                    .param(order.receipt()).update();
        }
    }

    private record PreviousPayment(String gatewayOrderId, String state) {}

    private static boolean advances(String current, String next) {
        return switch (current) {
            case "CREATED" -> !"CREATED".equals(next);
            case "AUTHORIZED" -> "FAILED".equals(next) || "CAPTURED".equals(next);
            case "FAILED" -> "CAPTURED".equals(next);
            case "CAPTURED" -> false;
            default -> throw new IllegalArgumentException("Unexpected payment state");
        };
    }

    private static final String CAPTURE = """
            SELECT p.amount_paise FROM payments p JOIN payment_orders o USING (gateway_order_id)
            JOIN invoices i ON i.invoice_id=o.invoice_id WHERE p.payment_id=? AND p.state='CAPTURED'
            """;

    RefundRow reserveRefund(long company, String payment, long amount, String key, String receipt) {
        access.lockVerifiedCompany(company);
        long captured = jdbc.sql(CAPTURE + " AND i.company_id=? FOR UPDATE")
                .params(payment, company).query(Long.class).optional().orElseThrow(PaymentLedger::missing);
        var previous = jdbc.sql("SELECT * FROM refunds WHERE payment_id=? AND request_key=?")
                .params(payment, key).query(RefundRow.class).optional();
        if (previous.isPresent()) {
            if (previous.get().amountPaise() != amount) {
                throw conflict("Refund key already used with another amount.");
            }
            return previous.get();
        }
        long reserved = jdbc.sql("""
                SELECT COALESCE(SUM(amount_paise),0) FROM refunds WHERE payment_id=? AND state <> 'FAILED'
                """).param(payment).query(Long.class).single();
        if (amount <= 0 || amount > captured - reserved) {
            throw conflict("Amount exceeds the remaining refundable balance.");
        }
        jdbc.sql("""
                INSERT INTO refunds (receipt, payment_id, request_key, amount_paise, state, check_after)
                VALUES (?, ?, ?, ?, 'REQUESTED', UTC_TIMESTAMP(6) + INTERVAL 1 MINUTE)
                """).params(receipt, payment, key, amount).update();
        return new RefundRow(receipt, payment, null, amount, "REQUESTED");
    }

    void rejectRefund(String receipt) {
        jdbc.sql("UPDATE refunds SET state='FAILED' WHERE receipt=? AND state='REQUESTED'")
                .param(receipt).update();
    }

    RefundRow recordRefund(PaymentGateway.Refund result, RefundRow expected) {
        long captured = jdbc.sql(CAPTURE + " FOR UPDATE").param(result.paymentId())
                .query(Long.class).optional().orElseThrow(() -> pending("Waiting for payment capture."));
        if (expected != null && (!expected.paymentId().equals(result.paymentId())
                || expected.amountPaise() != result.amount()
                || (expected.gatewayRefundId() != null && !expected.gatewayRefundId().equals(result.id()))
                || (expected.gatewayRefundId() == null && result.receipt() != null
                    && !expected.receipt().equals(result.receipt())))) {
            throw conflict("Refund does not match the reservation.");
        }
        String reference = expected == null ? result.receipt() : expected.receipt();
        var existing = jdbc.sql("""
                SELECT * FROM refunds WHERE gateway_refund_id=? OR receipt=?
                """).params(result.id(), reference).query(RefundRow.class).optional();
        String receipt;
        if (existing.isPresent()) {
            var saved = existing.get();
            if (!saved.paymentId().equals(result.paymentId()) || saved.amountPaise() != result.amount()
                    || (saved.gatewayRefundId() != null && !saved.gatewayRefundId().equals(result.id()))) {
                throw conflict("Conflicting gateway refund.");
            }
            if ("PROCESSED".equals(saved.state()) || ("FAILED".equals(saved.state())
                    && !"PROCESSED".equals(result.state()))) {
                return saved;
            }
            receipt = saved.receipt();
        } else {
            // A signed event may describe a refund initiated in the merchant dashboard.
            receipt = UUID.randomUUID().toString();
            jdbc.sql("""
                    INSERT INTO refunds (receipt, payment_id, amount_paise, state, check_after)
                    VALUES (?, ?, ?, 'REQUESTED', UTC_TIMESTAMP(6) + INTERVAL 1 MINUTE)
                    """).params(receipt, result.paymentId(), result.amount()).update();
        }
        long processed = jdbc.sql("""
                SELECT COALESCE(SUM(amount_paise),0) FROM refunds WHERE payment_id=? AND state='PROCESSED'
                """).param(result.paymentId()).query(Long.class).single();
        if ("PROCESSED".equals(result.state()) && result.amount() > captured - processed) {
            throw conflict("Processed refunds exceed the capture.");
        }
        jdbc.sql("""
                UPDATE refunds SET gateway_refund_id=?,
                last_failure=IF(state='REQUESTED',NULL,last_failure),
                failure_count=IF(state='REQUESTED',0,failure_count), state=?,
                processed_at=IF(?='PROCESSED', UTC_TIMESTAMP(6), NULL) WHERE receipt=?
                """).params(result.id(), result.state(), result.state(), receipt).update();
        return new RefundRow(receipt, result.paymentId(), result.id(), result.amount(), result.state());
    }

    private static ResponseStatusException pending(String message) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, timeoutString = "${PAYMENTS_WEBHOOK_SECONDS:5}")
    void acceptEvent(String id, PaymentGateway.Event event) {
        if (event.payment() == null && event.refund() == null) {
            return;
        }
        String entity = event.payment() != null ? event.payment().id() : event.refund().id();
        try {
            jdbc.sql("""
                    INSERT INTO payment_events (event_id, event_type, entity_id, body_hash) VALUES (?, ?, ?, ?)
                    """).params(id, event.type(), entity, event.hash()).update();
        } catch (DuplicateKeyException duplicate) {
            String hash = jdbc.sql("SELECT body_hash FROM payment_events WHERE event_id=?")
                    .param(id).query(String.class).single();
            if (!event.hash().equals(hash)) {
                throw conflict("Webhook identifier reused with different content.");
            }
            return;
        }
        if (event.payment() != null) {
            recordPayment(event.payment());
        } else {
            recordRefund(event.refund(), null);
        }
    }

    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Issued invoice or payment not found.");
    }

    static ResponseStatusException conflict(String detail) {
        return new ResponseStatusException(HttpStatus.CONFLICT, detail);
    }
}
