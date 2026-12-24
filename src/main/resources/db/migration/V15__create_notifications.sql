CREATE TABLE notification_outbox (
    event_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient VARCHAR(64) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    reference_type VARCHAR(32) NOT NULL,
    reference_id BIGINT NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt DATETIME(6),
    delivered_at DATETIME(6),
    INDEX idx_notification_due (next_attempt, event_id)
);

CREATE TABLE notifications (
    event_id BIGINT PRIMARY KEY,
    recipient VARCHAR(64) NOT NULL,
    read_at DATETIME(6),
    FOREIGN KEY (event_id) REFERENCES notification_outbox(event_id),
    INDEX idx_inbox (recipient, event_id),
    INDEX idx_unread (recipient, read_at, event_id)
);
