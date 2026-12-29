package com.evms.Ev.managment.System.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class NotificationEvents {
    private final JdbcTemplate db;

    public void installation(long id, boolean toCustomer, String type) {
        String recipient = toCustomer ? "CONCAT('CUSTOMER:',customer_id)" : "CONCAT('EV_COMPANY:',company_id)";
        int count = db.update("""
                INSERT INTO notification_outbox
                    (recipient,event_type,reference_type,reference_id,occurred_at,next_attempt)
                SELECT %s,?,'INSTALLATION',request_id,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)
                FROM installation_requests WHERE request_id=?
                """.formatted(recipient), type, id);
        if (count != 1) throw new IllegalStateException("Missing installation recipient");
    }

    public void registered(long company) {
        db.update("""
                INSERT INTO notification_outbox
                    (recipient,event_type,reference_type,reference_id,occurred_at,next_attempt)
                SELECT CONCAT('ADMIN:',admin_id),'VERIFICATION_REQUESTED','COMPANY',?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)
                FROM admins WHERE status='ACTIVE'
                """, company);
    }

    public void record(String recipient, String type, String reference, long id) {
        db.update("""
                INSERT INTO notification_outbox
                    (recipient,event_type,reference_type,reference_id,occurred_at,next_attempt)
                VALUES (?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))
                """, recipient, type, reference, id);
        if (recipient.startsWith("CUSTOMER:") && reference.startsWith("WARRANTY")) {
            db.update("""
                    INSERT INTO warranty_delivery(event_id,channel)
                    SELECT LAST_INSERT_ID(),channels.channel FROM warranty_preferences p
                    CROSS JOIN (SELECT 'EMAIL' AS channel UNION ALL SELECT 'SMS') channels
                    WHERE p.customer_id=? AND IF(channels.channel='EMAIL',p.email_enabled,p.sms_enabled)
                    """, Long.parseLong(recipient.substring(9)));
        }
    }
}
