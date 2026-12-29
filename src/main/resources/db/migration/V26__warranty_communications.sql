CREATE TABLE warranty_preferences (
 customer_id BIGINT PRIMARY KEY,
 email_enabled BOOLEAN NOT NULL,
 sms_enabled BOOLEAN NOT NULL,
 changed_at DATETIME(6) NOT NULL,
 FOREIGN KEY(customer_id) REFERENCES customers(customer_id)
);

CREATE TABLE warranty_delivery (
 event_id BIGINT NOT NULL,
 channel VARCHAR(8) NOT NULL,
 attempts INT NOT NULL DEFAULT 0,
 state VARCHAR(12) NOT NULL DEFAULT 'PENDING',
 next_attempt DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 PRIMARY KEY(event_id,channel),
 INDEX idx_delivery_due(state,next_attempt),
 FOREIGN KEY(event_id) REFERENCES notification_outbox(event_id)
);

CREATE TABLE warranty_reminders (
 source_type VARCHAR(24) NOT NULL,
 source_id BIGINT NOT NULL,
 appointment DATETIME(6) NOT NULL,
 PRIMARY KEY(source_type,source_id,appointment)
);

CREATE TABLE warranty_feedback (
 claim_id BIGINT PRIMARY KEY,
 rating INT NOT NULL CHECK(rating BETWEEN 1 AND 5),
 comments VARCHAR(1000),
 submitted_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 FOREIGN KEY(claim_id) REFERENCES warranty_claims(id)
);
