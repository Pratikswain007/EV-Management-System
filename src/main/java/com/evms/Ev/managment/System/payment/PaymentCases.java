package com.evms.Ev.managment.System.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class PaymentCases {
    private final JdbcClient jdbc;

    record CaseRow(long caseId, String kind, String receipt, long adminId, String initialReason,
            LocalDateTime claimedAt, LocalDateTime closedAt, LocalDateTime recheckAfter, long generation) {}
    record Entry(long entryId, Long adminId, String action, String note, LocalDateTime recordedAt) {}

    @Transactional
    public CaseRow claim(String kind, String receipt, long admin) {
        var existing = jdbc.sql("SELECT * FROM payment_cases WHERE kind=? AND receipt=?")
                .params(kind, receipt).query(CaseRow.class).optional();
        if (existing.isPresent()) {
            return owner(existing.get(), admin);
        }
        jdbc.sql("""
                INSERT INTO payment_cases(kind, receipt, admin_id, initial_reason)
                SELECT kind, receipt, ?, last_failure FROM payment_review_queue WHERE kind=? AND receipt=?
                ON DUPLICATE KEY UPDATE case_id=payment_cases.case_id
                """).params(admin, kind, receipt).update();
        var row = jdbc.sql("SELECT * FROM payment_cases WHERE kind=? AND receipt=? FOR UPDATE")
                .params(kind, receipt).query(CaseRow.class).optional().orElseThrow(PaymentCases::missing);
        owner(row, admin);
        if (jdbc.sql("SELECT COUNT(*) FROM payment_case_history WHERE case_id=? FOR UPDATE")
                .param(row.caseId()).query(Long.class).single() == 0) {
            log(row.caseId(), admin, "CLAIMED", null);
        }
        return row;
    }

    private static CaseRow owner(CaseRow row, long admin) {
        if (row.adminId() != admin) {
            throw PaymentLedger.conflict("Another administrator owns this case.");
        }
        return row;
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Review case or flagged transaction not found.");
    }

    List<CaseRow> list(int page, int size) {
        return jdbc.sql("SELECT * FROM payment_cases ORDER BY case_id DESC LIMIT ? OFFSET ?")
                .params(size, (long) page * size).query(CaseRow.class).list();
    }

    List<Entry> history(long id, int page, int size) {
        jdbc.sql("SELECT case_id FROM payment_cases WHERE case_id=?").param(id).query(Long.class)
                .optional().orElseThrow(PaymentCases::missing);
        return jdbc.sql("SELECT * FROM payment_case_history WHERE case_id=? ORDER BY entry_id DESC LIMIT ? OFFSET ?")
                .params(id, size, (long) page * size).query(Entry.class).list();
    }

    @Transactional
    public void update(long id, long admin, String note) {
        var row = owner(lock(id), admin);
        if (row.closedAt() != null) {
            throw PaymentLedger.conflict("This investigation is closed.");
        }
        if (note != null) {
            log(id, admin, "NOTE", note.strip());
        } else if (row.recheckAfter() == null) {
            jdbc.sql("UPDATE payment_cases SET recheck_after=UTC_TIMESTAMP(6) WHERE case_id=?").param(id).update();
            log(id, admin, "RECHECK_REQUESTED", null);
        }
    }

    @Transactional
    public CaseRow lease(long id) {
        int claimed = jdbc.sql("""
                UPDATE payment_cases SET recheck_after=UTC_TIMESTAMP(6)+INTERVAL 5 MINUTE,generation=generation+1
                WHERE case_id=? AND closed_at IS NULL AND recheck_after<=UTC_TIMESTAMP(6)
                """).param(id).update();
        return claimed == 1 ? lock(id) : null;
    }

    @Transactional
    public void finish(CaseRow lease, String result) {
        var row = lock(lease.caseId());
        if (row.closedAt() == null && row.generation() == lease.generation()) {
            jdbc.sql("UPDATE payment_cases SET recheck_after=NULL WHERE case_id=?").param(row.caseId()).update();
            log(row.caseId(), null, result, null);
        }
    }

    @Transactional
    public void close(long id) {
        int changed = jdbc.sql("""
                UPDATE payment_cases c SET closed_at=UTC_TIMESTAMP(6),recheck_after=NULL
                WHERE case_id=? AND closed_at IS NULL AND (
                  (kind='ORDER' AND EXISTS (SELECT 1 FROM payment_orders o WHERE o.receipt=c.receipt AND o.state='PAID'))
                  OR (kind='REFUND' AND EXISTS (SELECT 1 FROM refunds r WHERE r.receipt=c.receipt
                    AND r.gateway_refund_id IS NOT NULL AND r.state IN ('PROCESSED','FAILED'))))
                """).param(id).update();
        if (changed == 1) {
            log(id, null, "CLOSED_VERIFIED", null);
        }
    }

    private CaseRow lock(long id) {
        return jdbc.sql("SELECT * FROM payment_cases WHERE case_id=? FOR UPDATE").param(id)
                .query(CaseRow.class).optional().orElseThrow(PaymentCases::missing);
    }

    private void log(long id, Long admin, String action, String note) {
        jdbc.sql("INSERT INTO payment_case_history(case_id,admin_id,action,note) VALUES (?,?,?,?)")
                .params(id, admin, action, note).update();
    }
}
