package com.evms.Ev.managment.System.warranty;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class WarrantyCommunications {
    private final Claims claims;
    private final JdbcClient db;
    private final NotificationEvents events;
    private static final String PREFS="/api/customers/warranties/preferences";

    record Preferences(@NotNull Boolean emailEnabled, @NotNull Boolean smsEnabled) {}
    record Feedback(@Min(1) @Max(5) int rating, @Size(max=1000) String comments) {}

    @GetMapping(PREFS)
    Preferences preferences(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("SELECT * FROM warranty_preferences WHERE customer_id=?")
                .param(jwt.<Number>getClaim("accountId").longValue()).query(Preferences.class)
                .optional().orElse(new Preferences(false,false));
    }

    @PutMapping(PREFS)
    @Transactional
    Preferences update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Preferences input) {
        long customer=jwt.<Number>getClaim("accountId").longValue();
        db.sql("""
                INSERT INTO warranty_preferences VALUES(?,?,?,UTC_TIMESTAMP(6)) AS incoming
                ON DUPLICATE KEY UPDATE email_enabled=incoming.email_enabled,
                sms_enabled=incoming.sms_enabled,changed_at=incoming.changed_at
                """).params(customer,input.emailEnabled,input.smsEnabled).update();
        db.sql("""
                UPDATE warranty_delivery d JOIN notification_outbox o USING(event_id)
                SET d.state='SKIPPED' WHERE o.recipient=? AND d.state='PENDING'
                AND NOT IF(d.channel='EMAIL',?,?)
                """).params(jwt.getSubject(),input.emailEnabled,input.smsEnabled).update();
        return input;
    }

    @PostMapping(ClaimController.C+"/{id}/feedback")
    @Transactional
    Feedback submit(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestBody @Valid Feedback input) {
        var claim=claims.owned(jwt,id);
        Claims.require(claim.is("RESOLVED","CLOSED") && db.sql("""
                SELECT COUNT(*) FROM warranty_claim_history WHERE claim_id=?
                AND action_name IN ('service-complete','finalize-replacement')
                """).param(id).query(Long.class).single()>0);
        var existing=db.sql("SELECT rating,comments FROM warranty_feedback WHERE claim_id=?")
                .param(id).query(Feedback.class).optional();
        if (existing.isPresent()) {
            Claims.require(existing.get().equals(input));
            return input;
        }
        db.sql("INSERT INTO warranty_feedback(claim_id,rating,comments) VALUES(?,?,?)")
                .params(id,input.rating,input.comments).update();
        events.record("EV_COMPANY:"+claim.companyId(),"CLAIM_FEEDBACK","WARRANTY_CLAIM",id);
        return input;
    }

    @GetMapping({ClaimController.C+"/{id}/feedback",ClaimController.V+"/{id}/feedback",ClaimController.A+"/{id}/feedback"})
    @Transactional
    Map<String,Object> feedback(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        claims.owned(jwt,id);
        return db.sql("SELECT rating,comments,submitted_at FROM warranty_feedback WHERE claim_id=?")
                .param(id).query().listOfRows().stream().findFirst().orElseThrow(Claims::missing);
    }

    private record Visit(String sourceType,long sourceId,long customerId,String status,LocalDateTime appointment) {}

    @Scheduled(fixedDelay=60000)
    @Transactional
    void reminders() {
        var visits=db.sql("""
                SELECT v.* FROM (
                  SELECT 'WARRANTY_CLAIM' AS source_type,c.id AS source_id,c.customer_id,c.status,h.scheduled_at AS appointment
                  FROM warranty_claims c JOIN warranty_claim_history h ON h.claim_id=c.id AND h.status=c.status
                  WHERE c.status IN ('SERVICE_SCHEDULED','INSPECTION_SCHEDULED')
                  AND h.action_name IN ('schedule-service','schedule')
                  AND h.version=(SELECT MAX(x.version) FROM warranty_claim_history x
                     WHERE x.claim_id=c.id AND x.action_name=h.action_name)
                  UNION ALL
                  SELECT 'WARRANTY_REQUEST',id,customer_id,status,scheduled_at FROM warranty_requests
                  WHERE status='INSPECTION_SCHEDULED'
                ) v LEFT JOIN warranty_reminders r USING(source_type,source_id,appointment)
                WHERE r.source_id IS NULL AND v.appointment>UTC_TIMESTAMP(6)
                  AND v.appointment<=UTC_TIMESTAMP(6)+INTERVAL 24 HOUR ORDER BY v.appointment LIMIT 100
                """).query(Visit.class).list();
        for (Visit visit:visits) {
            if (db.sql("INSERT IGNORE INTO warranty_reminders VALUES(?,?,?)")
                    .params(visit.sourceType,visit.sourceId,visit.appointment).update()==1)
                events.record("CUSTOMER:"+visit.customerId,visit.status.startsWith("SERVICE")?
                        "SERVICE_REMINDER":"INSPECTION_REMINDER",visit.sourceType,visit.sourceId);
        }
        WarrantyOperations.heartbeat(db,"appointments");
    }
}
