CREATE INDEX idx_notification_reference ON notification_outbox
    (reference_type, reference_id, occurred_at, event_id);
