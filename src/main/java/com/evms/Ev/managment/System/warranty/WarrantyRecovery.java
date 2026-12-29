package com.evms.Ev.managment.System.warranty;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class WarrantyRecovery {
    private final JdbcClient db;
    private final WarrantySales sales;

    // The ledger may change through checkout, webhooks or reconciliation. Always re-read under lock.
    @Scheduled(fixedDelayString="${EVMS_WARRANTY_RECOVERY_MS:15000}")
    void poll() {
        var ids=db.sql("""
            SELECT DISTINCT r.id FROM warranty_requests r
            LEFT JOIN invoices i ON i.warranty_request_id=r.id
            LEFT JOIN invoice_payment_totals t ON i.invoice_id=t.invoice_id
            WHERE (r.open_family IS NOT NULL AND r.status<>'PAYMENT_REVIEW'
                AND (r.due_on<UTC_DATE() OR (r.status='PAYMENT_PENDING' AND NOT r.warned
                  AND r.due_on<=UTC_DATE()+INTERVAL 1 DAY)))
            OR (t.captured_paise>0 AND (t.refunded_paise=t.captured_paise OR NOT EXISTS(
                SELECT 1 FROM warranty_request_history h WHERE h.warranty_request_id=r.id AND h.status='REVIEW_REQUIRED'))
                AND (
                (i.purpose='INSPECTION' AND r.status='INSPECTION_REQUIRED')
                OR (i.purpose<>'INSPECTION' AND r.status='PAYMENT_PENDING')
                OR (r.status='EXPIRED' AND NOT EXISTS(
                    SELECT 1 FROM warranty_request_history h WHERE h.warranty_request_id=r.id
                    AND h.status=IF(i.purpose='INSPECTION','INSPECTION_PAID','PAID')))
                OR (t.refunded_paise>0 AND r.status<>'REFUNDED'
                    AND (r.status<>'PAYMENT_REVIEW' OR t.refunded_paise=t.captured_paise)
                    AND (i.purpose<>'INSPECTION' OR NOT EXISTS(
                       SELECT 1 FROM invoices j WHERE j.warranty_request_id=r.id AND j.purpose<>'INSPECTION')))))
            ORDER BY r.id
            """).query(Long.class).list();
        boolean successful=true;
        for (long id:ids) {
            try { sales.settle(id,false); }
            catch (RuntimeException failure) {
                successful=false;
                log.error("Warranty recovery failed for request {}",id,failure);
            }
        }
        if (successful) WarrantyOperations.heartbeat(db,"renewals");
    }
}
