package com.evms.Ev.managment.System.warranty;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import jakarta.validation.constraints.Min;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admins/warranties/operations")
@RequiredArgsConstructor
class WarrantyOperations {
    private final JdbcClient db;
    private final NotificationEvents events;
    @Value("${evms.messaging.enabled:false}") boolean messaging;
    @Value("${evms.notifications.enabled:false}") boolean inbox;
    @Value("${PAYMENTS_ENABLED:false}") boolean payments;

    static void heartbeat(JdbcClient db,String worker) {
        db.sql("""
                INSERT INTO warranty_worker_health VALUES(?,UTC_TIMESTAMP(6))
                ON DUPLICATE KEY UPDATE last_success=UTC_TIMESTAMP(6)
                """).param(worker).update();
    }

    private long count(String sql) {
        return db.sql(sql).query(Long.class).single();
    }

    private Map<String,Long> issues() {
        var issues=new TreeMap<String,Long>();
        issues.put("FAILED_PAYMENTS",count("""
                SELECT COUNT(*) FROM payments WHERE state='FAILED'
                AND created_at>=UTC_TIMESTAMP(6)-INTERVAL 1 HOUR
                """));
        issues.put("PAYMENT_REVIEW",count("SELECT COUNT(*) FROM payment_review_queue WHERE failure_count>=3"));
        issues.put("CLAIM_REVIEW",count("SELECT COUNT(*) FROM warranty_claims WHERE status='PAYMENT_REVIEW'"));
        issues.put("RENEWAL_REVIEW",count("SELECT COUNT(*) FROM warranty_requests WHERE status='PAYMENT_REVIEW'"));
        issues.put("INBOX_FAILURE",count("SELECT COUNT(*) FROM notification_outbox WHERE delivered_at IS NULL AND next_attempt IS NULL"));
        issues.put("DELIVERY_FAILURE",count("SELECT COUNT(*) FROM warranty_delivery WHERE state='FAILED'"));
        issues.put("DELIVERY_BACKLOG",count("""
                SELECT COUNT(*) FROM warranty_delivery WHERE state='PENDING'
                AND next_attempt<UTC_TIMESTAMP(6)-INTERVAL 10 MINUTE
                """));
        issues.put("STALE_WORKER",count("""
                SELECT COUNT(*) FROM (SELECT 'claims' worker UNION ALL SELECT 'renewals'
                    UNION ALL SELECT 'appointments') expected
                LEFT JOIN warranty_worker_health h USING(worker)
                WHERE h.last_success IS NULL OR h.last_success<UTC_TIMESTAMP(6)-INTERVAL 10 MINUTE
                """));
        return issues;
    }

    @GetMapping
    Map<String,Object> dashboard() {
        return Map.of("issues",issues(),"workers",db.sql("SELECT * FROM warranty_worker_health ORDER BY worker").query().listOfRows(),
                "delivery",db.sql("SELECT channel,state,COUNT(*) AS total FROM warranty_delivery GROUP BY channel,state").query().listOfRows(),
                "inboxEnabled",inbox,"messagingEnabled",messaging,"paymentMode",payments?"TEST":"DISABLED",
                "feedback",db.sql("SELECT COUNT(*) AS responses,AVG(rating) AS average_rating FROM warranty_feedback").query().singleRow());
    }

    @GetMapping("/audit")
    List<Map<String,Object>> audit(@RequestParam(defaultValue="0") @Min(0) int page) {
        return db.sql("SELECT * FROM warranty_operations_log ORDER BY id DESC LIMIT 100 OFFSET ?")
                .param(page*100L).query().listOfRows();
    }

    @PostMapping("/deliveries/{id}/{channel:EMAIL|SMS}/retry")
    @Transactional
    void retry(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@PathVariable String channel) {
        Claims.require(messaging && db.sql("""
                UPDATE warranty_delivery d JOIN notification_outbox o USING(event_id)
                SET d.state='PENDING',d.attempts=0,d.next_attempt=UTC_TIMESTAMP(6)
                WHERE d.event_id=? AND d.channel=? AND d.state='FAILED'
                AND o.occurred_at>UTC_TIMESTAMP(6)-INTERVAL 24 HOUR
                """).params(id,channel).update()==1);
        db.sql("INSERT INTO warranty_operations_log(actor,action_name,affected) VALUES(?,?,?)")
                .params(jwt.getSubject(),"RETRY_"+channel,id).update();
    }

    @GetMapping("/failures")
    List<Map<String,Object>> failures(@RequestParam(defaultValue="0") @Min(0) int page) {
        return db.sql("""
                SELECT event_id,channel,warranty_delivery.attempts,event_type,occurred_at FROM warranty_delivery
                JOIN notification_outbox USING(event_id) WHERE state='FAILED'
                ORDER BY event_id DESC,channel LIMIT 100 OFFSET ?
                """)
                .param(page*100L).query().listOfRows();
    }

    @Scheduled(fixedDelay=60000,initialDelay=30000)
    @Transactional
    void monitor() {
        issues().forEach((category,total)->{
            db.sql("INSERT IGNORE INTO warranty_alerts(category) VALUES(?)").param(category).update();
            db.sql("UPDATE warranty_alerts SET affected=?,last_sent=IF(?=0,NULL,last_sent) WHERE category=?")
                    .params(total,total,category).update();
            if (total>0 && db.sql("""
                    UPDATE warranty_alerts SET last_sent=UTC_TIMESTAMP(6)
                    WHERE category=? AND (last_sent IS NULL OR last_sent<UTC_TIMESTAMP(6)-INTERVAL 24 HOUR)
                    """).param(category).update()==1) {
                db.sql("INSERT INTO warranty_operations_log(actor,action_name,affected) VALUES('SYSTEM',?,?)")
                        .params(category,total).update();
                long id=count("SELECT LAST_INSERT_ID()");
                db.sql("SELECT admin_id FROM admins WHERE status='ACTIVE'").query(Long.class).list()
                        .forEach(admin->events.record("ADMIN:"+admin,"OPS_"+category,"OPERATIONS",id));
            }
        });
        heartbeat(db,"operations");
    }

    @Scheduled(fixedDelay=3600000)
    @Transactional
    void housekeeping() {
        db.sql("DELETE FROM api_request_limits WHERE minute_start<? LIMIT 10000")
                .param(System.currentTimeMillis()/60000-60).update();
        db.sql("DELETE FROM warranty_reminders WHERE appointment<UTC_TIMESTAMP()-INTERVAL 30 DAY LIMIT 1000").update();
        db.sql("""
                DELETE FROM warranty_delivery WHERE state IN ('ACCEPTED','SKIPPED')
                AND next_attempt<UTC_TIMESTAMP()-INTERVAL 90 DAY LIMIT 1000
                """).update();
    }
}
