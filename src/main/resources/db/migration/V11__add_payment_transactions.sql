-- All gateway amounts are integer paise. An order can have multiple checkout attempts.
CREATE TABLE payment_orders (
    receipt VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    invoice_id BIGINT NOT NULL,
    request_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    gateway_order_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin UNIQUE,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    currency CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency = 'INR'),
    state VARCHAR(16) NOT NULL CHECK (state IN ('CREATING','OPEN','PAID','REJECTED')),
    created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    check_after DATETIME(6) NOT NULL,
    active_invoice BIGINT GENERATED ALWAYS AS
        (CASE WHEN state IN ('CREATING','OPEN') THEN invoice_id END) STORED,
    UNIQUE (active_invoice),
    UNIQUE (invoice_id, request_key),
    INDEX idx_order_check (state, check_after),
    FOREIGN KEY (invoice_id) REFERENCES invoices(invoice_id),
    CHECK ((state IN ('OPEN','PAID')) = (gateway_order_id IS NOT NULL))
);

CREATE TABLE payments (
    payment_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    gateway_order_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    state VARCHAR(16) NOT NULL CHECK (state IN ('CREATED','AUTHORIZED','FAILED','CAPTURED')),
    method VARCHAR(64),
    failure_code VARCHAR(100),
    created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    captured_at DATETIME(6),
    CHECK ((state = 'CAPTURED') = (captured_at IS NOT NULL)),
    FOREIGN KEY (gateway_order_id) REFERENCES payment_orders(gateway_order_id)
);

CREATE TABLE refunds (
    receipt VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    payment_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin,
    gateway_refund_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin UNIQUE,
    amount_paise BIGINT NOT NULL CHECK (amount_paise > 0),
    state VARCHAR(16) NOT NULL CHECK (state IN ('REQUESTED','PENDING','PROCESSED','FAILED')),
    created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    processed_at DATETIME(6),
    check_after DATETIME(6) NOT NULL,
    UNIQUE (payment_id, request_key),
    INDEX idx_refund_check (state, check_after),
    FOREIGN KEY (payment_id) REFERENCES payments(payment_id),
    CHECK ((state = 'PROCESSED') = (processed_at IS NOT NULL)),
    CHECK (state NOT IN ('PROCESSED','PENDING') OR gateway_refund_id IS NOT NULL)
);

-- Keep event metadata, never card details or raw customer payloads.
CREATE TABLE payment_events (
    event_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    event_type VARCHAR(80) NOT NULL,
    entity_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    body_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    received_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    INDEX idx_event_entity (entity_id, received_at)
);

CREATE VIEW invoice_payment_totals AS
SELECT o.invoice_id, SUM(p.amount_paise) AS captured_paise,
       SUM(COALESCE(r.refunded, 0)) AS refunded_paise
FROM payment_orders o
JOIN payments p ON p.gateway_order_id = o.gateway_order_id AND p.state = 'CAPTURED'
LEFT JOIN (
    SELECT payment_id, SUM(amount_paise) AS refunded
    FROM refunds WHERE state = 'PROCESSED' GROUP BY payment_id
) r ON r.payment_id = p.payment_id
GROUP BY o.invoice_id;
