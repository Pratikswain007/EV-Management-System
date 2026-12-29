package com.evms.Ev.managment.System.warranty;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
class ClaimMonitor {
    private final JdbcClient db;
    private final Claims claims;
    private long cursor;

    @Scheduled(fixedDelayString = "${evms.claim.poll-ms:15000}")
    void poll() {
        var ids =
                db.sql(
                                """
                                SELECT id FROM warranty_claims c WHERE id>? AND
                                ((NOT warned AND due_at<UTC_TIMESTAMP(6)) OR EXISTS(SELECT 1 FROM claim_charges x WHERE x.claim_id=c.id AND x.captured>0))
                                ORDER BY id LIMIT 100
                                """)
                        .param(cursor)
                        .query(Long.class)
                        .list();
        boolean successful=true;
        for (long id : ids) {
            try {
                claims.recover(id);
            } catch (RuntimeException e) {
                successful=false;
                log.error("Claim recovery failed for {}", id, e);
            }
            cursor = id;
        }
        if (ids.size() < 100) cursor = 0;
        if (successful) WarrantyOperations.heartbeat(db,"claims");
    }
}
