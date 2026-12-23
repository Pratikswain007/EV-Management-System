ALTER TABLE payment_orders
    ADD COLUMN last_checked_at DATETIME(6),
    ADD COLUMN check_count BIGINT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN failure_count INT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN last_failure VARCHAR(48),
    ADD INDEX idx_review (last_failure, state, last_checked_at);

ALTER TABLE refunds
    ADD COLUMN last_checked_at DATETIME(6),
    ADD COLUMN check_count BIGINT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN failure_count INT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN last_failure VARCHAR(48),
    ADD INDEX idx_review (last_failure, state, last_checked_at);

CREATE VIEW payment_review_queue AS
SELECT 'ORDER' AS kind, receipt, invoice_id, gateway_order_id AS gateway_id, state,
       check_count, failure_count, last_failure, last_checked_at, check_after
FROM payment_orders WHERE state IN ('CREATING','OPEN') AND last_failure IS NOT NULL
UNION ALL
SELECT 'REFUND', r.receipt, o.invoice_id, r.gateway_refund_id, r.state,
       r.check_count, r.failure_count, r.last_failure, r.last_checked_at, r.check_after
FROM refunds r JOIN payments p USING (payment_id)
JOIN payment_orders o ON o.gateway_order_id=p.gateway_order_id
WHERE r.state IN ('REQUESTED','PENDING') AND r.last_failure IS NOT NULL;
