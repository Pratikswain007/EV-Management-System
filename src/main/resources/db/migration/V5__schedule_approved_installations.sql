-- Keep V2-V4 records valid. Scheduled visits retain the original acceptance and quotation.
ALTER TABLE installation_requests
    DROP CHECK chk_installation_decision,
    DROP CHECK chk_installation_quotation,
    ADD COLUMN starts_at_utc DATETIME(6),
    ADD COLUMN ends_at_utc DATETIME(6),
    ADD INDEX idx_company_schedule (company_id, starts_at_utc, request_id),
    ADD CONSTRAINT chk_request_decision CHECK (
        status IN ('PENDING', 'CANCELLED', 'ACCEPTED', 'REJECTED', 'SCHEDULED')
        AND (status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (status = 'CANCELLED') = (cancellation_reason IS NOT NULL)
        AND (status IN ('ACCEPTED', 'SCHEDULED')) = (accepted_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejected_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT chk_request_quotation CHECK (
        (quotation_status IS NULL
            AND quoted_at IS NULL AND quotation_decided_at IS NULL AND quotation_rejection_reason IS NULL
            AND equipment_cost IS NULL AND labour_cost IS NULL AND tax_amount IS NULL)
        OR (quotation_status IS NOT NULL AND status IN ('ACCEPTED', 'SCHEDULED') AND quoted_at IS NOT NULL
            AND equipment_cost IS NOT NULL AND equipment_cost >= 0
            AND labour_cost IS NOT NULL AND labour_cost >= 0
            AND tax_amount IS NOT NULL AND tax_amount >= 0
            AND equipment_cost + labour_cost > 0
            AND quotation_status IN ('ISSUED', 'APPROVED', 'REJECTED')
            AND (quotation_status = 'ISSUED') = (quotation_decided_at IS NULL)
            AND (quotation_status = 'REJECTED') = (quotation_rejection_reason IS NOT NULL))
    ),
    ADD CONSTRAINT chk_request_schedule CHECK (
        (status <> 'SCHEDULED' AND starts_at_utc IS NULL AND ends_at_utc IS NULL)
        OR (status = 'SCHEDULED' AND quotation_status IS NOT NULL AND quotation_status = 'APPROVED'
            AND starts_at_utc IS NOT NULL AND ends_at_utc IS NOT NULL AND starts_at_utc < ends_at_utc)
    );
