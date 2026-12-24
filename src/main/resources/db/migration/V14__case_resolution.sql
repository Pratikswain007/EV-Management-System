ALTER TABLE payment_cases
    ADD status VARCHAR(24) NOT NULL DEFAULT 'INVESTIGATING',
    ADD resolution_type VARCHAR(32),
    ADD resolution_reason VARCHAR(1000),
    ADD resolved_by BIGINT,
    ADD reopened_by BIGINT,
    ADD reopened_at DATETIME(6),
    ADD FOREIGN KEY (resolved_by) REFERENCES admins(admin_id),
    ADD FOREIGN KEY (reopened_by) REFERENCES admins(admin_id);

UPDATE payment_cases SET status='RESOLVED', resolution_type='LEGACY_VERIFIED',
    resolution_reason='Verified by Phase 23 worker' WHERE closed_at IS NOT NULL;

ALTER TABLE payment_cases ADD CHECK (status IN ('INVESTIGATING','ESCALATED','MERCHANT_REVIEW','REOPENED','RESOLVED')),
    ADD CHECK ((status='RESOLVED') = (closed_at IS NOT NULL));

ALTER TABLE payment_case_history
    ADD previous_status VARCHAR(24),
    ADD new_status VARCHAR(24),
    ADD outcome VARCHAR(32);

-- Historical transitions were not recorded. Preserve the original action and time.
CREATE VIEW verified_case_outcomes AS
SELECT c.case_id, 'ORDER_PAID' AS outcome
FROM payment_cases c JOIN payment_orders o ON c.kind='ORDER' AND o.receipt=c.receipt
WHERE o.state='PAID' AND EXISTS (SELECT 1 FROM payments p WHERE p.gateway_order_id=o.gateway_order_id
    AND p.state='CAPTURED' AND p.amount_paise=o.amount_paise)
UNION ALL
SELECT c.case_id, CONCAT('REFUND_',r.state)
FROM payment_cases c JOIN refunds r ON c.kind='REFUND' AND r.receipt=c.receipt
WHERE r.gateway_refund_id IS NOT NULL AND r.state IN ('PROCESSED','FAILED');
