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
            LocalDateTime claimedAt, LocalDateTime closedAt, LocalDateTime recheckAfter, long generation,
            String status, String resolutionType, String resolutionReason, Long resolvedBy,
            Long reopenedBy, LocalDateTime reopenedAt) {}
    record Entry(long entryId, Long adminId, String action, String note, LocalDateTime recordedAt,
            String previousStatus, String newStatus, String outcome, String kind, String receipt) {}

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
            log(row, admin, "CLAIMED", row.initialReason(), row.status(), null);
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
        return jdbc.sql("SELECT h.*, c.kind, c.receipt FROM payment_case_history h JOIN payment_cases c USING(case_id) "
                + "WHERE h.case_id=? ORDER BY entry_id DESC LIMIT ? OFFSET ?")
                .params(id, size, (long) page * size).query(Entry.class).list();
    }

    @Transactional
    public void update(long id, long admin, String note) {
        var row = owner(lock(id), admin);
        if (row.closedAt() != null) {
            throw PaymentLedger.conflict("This investigation is closed.");
        }
        if (note != null) {
            log(row, admin, "NOTE", note.strip(), row.status(), null);
        } else if (row.recheckAfter() == null) {
            jdbc.sql("UPDATE payment_cases SET recheck_after=UTC_TIMESTAMP(6) WHERE case_id=?").param(id).update();
            log(row, admin, "RECHECK_REQUESTED", null, row.status(), null);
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
            log(row, null, result, null, row.status(), null);
        }
    }

    @Transactional
    public void close(long id) {
        var row = lock(id);
        if ("INVESTIGATING".equals(row.status()) && row.reopenedAt() == null) {
            resolve(row, null, "Verified automatically from the payment ledger");
        }
    }

    CaseRow detail(long id) {
        return jdbc.sql("SELECT * FROM payment_cases WHERE case_id=?").param(id)
                .query(CaseRow.class).optional().orElseThrow(PaymentCases::missing);
    }

    enum Action { RESOLVE, ESCALATE, MERCHANT_REVIEW, REOPEN, RESUME }

    @Transactional
    public CaseRow decide(long id, long admin, Action action, String reason) {
        var row = owner(lock(id), admin);
        if ((row.closedAt() != null) != (action == Action.REOPEN)) {
            throw PaymentLedger.conflict("Only a resolved case can be reopened. Reopen it before further actions.");
        }
        if (action == Action.RESOLVE) {
            resolve(row, admin, reason);
        } else {
            String next = switch (action) {
                case ESCALATE -> "ESCALATED";
                case MERCHANT_REVIEW -> "MERCHANT_REVIEW";
                case RESUME -> "INVESTIGATING";
                case REOPEN -> "REOPENED";
                default -> throw new IllegalStateException();
            };
            if (next.equals(row.status())) {
                throw PaymentLedger.conflict("Case already has this status.");
            }
            if (action == Action.REOPEN) {
                jdbc.sql("""
                        UPDATE payment_cases SET status=?, closed_at=NULL, resolution_type=NULL,
                            resolution_reason=NULL, resolved_by=NULL, reopened_by=?, reopened_at=UTC_TIMESTAMP(6)
                        WHERE case_id=?
                        """).params(next, admin, id).update();
            } else {
                jdbc.sql("UPDATE payment_cases SET status=? WHERE case_id=?").params(next, id).update();
            }
            log(row, admin, action.name(), reason, next, null);
        }
        return lock(id);
    }

    private void resolve(CaseRow row, Long admin, String reason) {
        String outcome = jdbc.sql("SELECT outcome FROM verified_case_outcomes WHERE case_id=?")
                .param(row.caseId()).query(String.class).optional().orElseThrow(
                        () -> PaymentLedger.conflict("The ledger has no verified final outcome."));
        jdbc.sql("""
                UPDATE payment_cases SET status='RESOLVED', closed_at=UTC_TIMESTAMP(6),
                    resolution_type=?, resolution_reason=?, resolved_by=?, recheck_after=NULL,
                    generation=generation+1 WHERE case_id=?
                """).params(outcome, reason, admin, row.caseId()).update();
        log(row, admin, "CLOSED_VERIFIED", reason, "RESOLVED", outcome);
    }

    private CaseRow lock(long id) {
        return jdbc.sql("SELECT * FROM payment_cases WHERE case_id=? FOR UPDATE").param(id)
                .query(CaseRow.class).optional().orElseThrow(PaymentCases::missing);
    }

    private void log(CaseRow row, Long admin, String action, String note, String next, String outcome) {
        jdbc.sql("""
                INSERT INTO payment_case_history(case_id,admin_id,action,note,previous_status,new_status,outcome)
                VALUES (?,?,?,?,?,?,?)
                """).params(row.caseId(), admin, action, note, "CLAIMED".equals(action) ? "OPEN" : row.status(),
                        next, outcome).update();
    }
}
