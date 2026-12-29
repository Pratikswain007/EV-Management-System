package com.evms.Ev.managment.System.payment;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
class ClaimRefundWorker {
    private final JdbcClient db;
    private final PaymentService service;

    record Due(long companyId, String paymentId, long amount) {}

    @Scheduled(fixedDelayString = "${evms.claim.refund-ms:60000}")
    void poll() {
        var due =
                db.sql(
                                """
                                SELECT i.company_id,p.payment_id,p.amount_paise AS amount
                                FROM warranty_claims c JOIN invoices i ON i.claim_id=c.id JOIN payment_orders o USING(invoice_id)
                                JOIN payments p USING(gateway_order_id)
                                WHERE p.state='CAPTURED' AND IF(i.purpose='CLAIM_INSPECTION',c.refund_due,c.status='CANCELLED')
                                AND NOT EXISTS(SELECT 1 FROM refunds f WHERE f.payment_id=p.payment_id)
                                ORDER BY p.payment_id LIMIT 100
                                """)
                        .query(Due.class)
                        .list();
        for (var d : due) {
            try {
                service.refund(d.companyId, d.paymentId, d.amount, "claim-refund-" + d.paymentId);
            } catch (RuntimeException ex) {
                log.warn("Claim refund requires reconciliation for company {}", d.companyId);
            }
        }
    }
}
