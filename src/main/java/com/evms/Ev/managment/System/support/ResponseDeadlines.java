package com.evms.Ev.managment.System.support;

import com.evms.Ev.managment.System.notification.NotificationEvents;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ResponseDeadlines {
    private final JdbcTemplate db;
    private final NotificationEvents notifications;

    @Value("${evms.support.low-minutes:2880}") private int low;
    @Value("${evms.support.medium-minutes:1440}") private int medium;
    @Value("${evms.support.high-minutes:240}") private int high;
    @Value("${evms.support.critical-minutes:60}") private int critical;

    @jakarta.annotation.PostConstruct
    void validate() {
        if (critical < 1 || high < critical || medium < high || low < medium || low > 525600)
            throw new IllegalArgumentException("Support targets must increase from critical to low within one year");
    }

    void schedule(long id, String priority) {
        int minutes = switch (priority) {
            case "LOW" -> low;
            case "MEDIUM" -> medium;
            case "HIGH" -> high;
            case "CRITICAL" -> critical;
            default -> throw new IllegalArgumentException("Unknown priority");
        };
        db.update("""
                UPDATE support_tickets SET first_response_due_at=TIMESTAMPADD(MINUTE,?,created_at_utc),
                    reminder_at=TIMESTAMPADD(SECOND,?,created_at_utc)
                WHERE ticket_id=? AND first_responded_at IS NULL AND breached_at IS NULL
                    AND (first_response_due_at IS NULL OR first_response_due_at>UTC_TIMESTAMP(6))
                """, minutes, minutes * 45, id);
    }

    void respond(long id) {
        // The caller holds the ticket lock. Preserve a breach that falls between polls.
        int late = db.update("""
                INSERT INTO support_ticket_history(ticket_id,actor_type,actor_id,action,previous_status,new_status)
                SELECT ticket_id,'SYSTEM',0,'TICKET_SLA_BREACHED',status,status FROM support_tickets
                WHERE ticket_id=? AND first_responded_at IS NULL AND breached_at IS NULL
                  AND first_response_due_at<UTC_TIMESTAMP(6)
                """,id);
        if (late == 1) admins("TICKET_SLA_BREACHED",id);
        db.update("""
                UPDATE support_tickets SET first_responded_at=UTC_TIMESTAMP(6),
                    breached_at=IF(UTC_TIMESTAMP(6)>first_response_due_at,first_response_due_at,NULL)
                WHERE ticket_id=? AND first_responded_at IS NULL
                """, id);
    }

    List<Long> pending() {
        return db.queryForList("""
                SELECT ticket_id FROM support_tickets
                WHERE first_responded_at IS NULL AND breached_at IS NULL
                  AND status NOT IN ('CLOSED','RESOLVED')
                  AND (first_response_due_at<=UTC_TIMESTAMP(6)
                    OR (reminded_at IS NULL AND reminder_at<=UTC_TIMESTAMP(6)))
                ORDER BY first_response_due_at,ticket_id LIMIT 100
                """, Long.class);
    }

    @Transactional
    public void check(long id) {
        var rows = db.query("""
                SELECT status,assigned_admin_id,company_id,category,customer_id,
                    first_response_due_at<=UTC_TIMESTAMP(6) FROM support_tickets
                WHERE ticket_id=? AND first_responded_at IS NULL AND breached_at IS NULL
                  AND status NOT IN ('RESOLVED','CLOSED')
                  AND (first_response_due_at<=UTC_TIMESTAMP(6)
                    OR (reminded_at IS NULL AND reminder_at<=UTC_TIMESTAMP(6)))
                FOR UPDATE SKIP LOCKED
                """, (rs,n) -> new Due(rs.getString(1),rs.getObject(2,Long.class),
                rs.getObject(3,Long.class),rs.getString(4),rs.getLong(5),rs.getBoolean(6)), id);
        if (rows.isEmpty()) return;
        Due ticket = rows.getFirst();
        String event = ticket.overdue ? "TICKET_SLA_BREACHED" : "TICKET_REMINDER";
        String target = ticket.overdue ? "ESCALATED" : ticket.status;
        if (ticket.overdue) {
            db.update("""
                    UPDATE support_tickets SET breached_at=first_response_due_at,status='ESCALATED',
                        updated_at_utc=UTC_TIMESTAMP(6),version=version+1 WHERE ticket_id=?
                    """, id);
            if (!ticket.status.equals("ESCALATED"))
                notifications.record("CUSTOMER:"+ticket.customer,"TICKET_ESCALATED","TICKET",id);
        } else {
            db.update("UPDATE support_tickets SET reminded_at=UTC_TIMESTAMP(6) WHERE ticket_id=?",id);
        }
        db.update("""
                INSERT INTO support_ticket_history(ticket_id,actor_type,actor_id,action,previous_status,new_status)
                VALUES (?,'SYSTEM',0,?,?,?)
                """,id,event,ticket.status,target);
        if (ticket.overdue) {
            admins(event,id);
        } else if (ticket.admin != null) {
            notifications.record("ADMIN:"+ticket.admin,event,"TICKET",id);
        } else if (ticket.company != null && !ticket.status.equals("ESCALATED")
                && !List.of("PAYMENT","REFUND","COMPANY_COMPLAINT","GENERAL").contains(ticket.category)) {
            notifications.record("EV_COMPANY:"+ticket.company,event,"TICKET",id);
        } else {
            admins(event,id);
        }
    }

    private void admins(String event,long id) {
        db.queryForList("SELECT admin_id FROM admins WHERE status='ACTIVE'",Long.class)
                .forEach(admin -> notifications.record("ADMIN:"+admin,event,"TICKET",id));
    }

    private record Due(String status, Long admin, Long company, String category, long customer, boolean overdue) {}
}
