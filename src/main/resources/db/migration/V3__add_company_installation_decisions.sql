ALTER TABLE installation_requests
    DROP CHECK chk_installation_state,
    ADD COLUMN accepted_at DATETIME(6),
    ADD COLUMN rejected_at DATETIME(6),
    ADD COLUMN rejection_reason VARCHAR(500),
    ADD CONSTRAINT chk_installation_decision CHECK (
        status IN ('PENDING', 'CANCELLED', 'ACCEPTED', 'REJECTED')
        AND (status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (status = 'CANCELLED') = (cancellation_reason IS NOT NULL)
        AND (status = 'ACCEPTED') = (accepted_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejected_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    );
