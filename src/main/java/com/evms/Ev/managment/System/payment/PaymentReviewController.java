package com.evms.Ev.managment.System.payment;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
class PaymentReviewController {
    private final JdbcClient jdbc;

    record Case(String kind, String receipt, long invoiceId, String gatewayId, String state,
            long checkCount, int failureCount, String lastFailure, LocalDateTime lastCheckedAt,
            LocalDateTime checkAfter) {}

    @GetMapping("/api/admins/payments/reconciliation")
    public ResponseEntity<List<Case>> unresolved(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "25") @Min(1) @Max(100) int size) {
        var cases = jdbc.sql("""
                SELECT * FROM payment_review_queue
                ORDER BY last_checked_at, kind, receipt LIMIT ? OFFSET ?
                """).params(size, (long) page * size).query(Case.class).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cases);
    }
}
