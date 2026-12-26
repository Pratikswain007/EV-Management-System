ALTER TABLE support_tickets
    ADD first_response_due_at DATETIME(6),
    ADD first_responded_at DATETIME(6),
    ADD reminder_at DATETIME(6),
    ADD reminded_at DATETIME(6),
    ADD breached_at DATETIME(6),
    ADD INDEX idx_response_due (first_responded_at, breached_at, first_response_due_at),
    ADD INDEX idx_response_reminder (first_responded_at, reminded_at, reminder_at);

-- Recover actual public responses and resolutions for tickets created before V19.
UPDATE support_tickets t JOIN (
    SELECT ticket_id, MIN(response_at) AS first_at FROM (
        SELECT ticket_id, created_at_utc AS response_at FROM support_ticket_messages
        WHERE visibility='PUBLIC' AND author_type IN ('ADMIN','EV_COMPANY')
        UNION ALL
        SELECT ticket_id, created_at_utc FROM support_ticket_history WHERE action='RESOLVE'
    ) responses GROUP BY ticket_id
) h ON h.ticket_id=t.ticket_id SET t.first_responded_at=h.first_at;

-- Existing tickets use the original Phase 28 targets.
UPDATE support_tickets SET first_response_due_at=TIMESTAMPADD(HOUR,
    CASE priority WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 4 WHEN 'MEDIUM' THEN 24 ELSE 48 END,created_at_utc);
UPDATE support_tickets SET reminder_at=TIMESTAMPADD(MINUTE,
    TIMESTAMPDIFF(MINUTE,created_at_utc,first_response_due_at)*3 DIV 4,created_at_utc),
    breached_at=IF(first_responded_at>first_response_due_at,first_response_due_at,NULL);
