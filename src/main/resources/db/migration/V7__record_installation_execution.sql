-- Preserve existing decisions, quotations and planned visits. Only new transitions record actual times.
ALTER TABLE installation_requests
    DROP CHECK chk_request_decision,
    DROP CHECK chk_request_quotation,
    DROP CHECK chk_request_schedule,
    DROP CHECK chk_request_assignment,
    ADD COLUMN started_at_utc DATETIME(6),
    ADD COLUMN completed_at_utc DATETIME(6),
    ADD CONSTRAINT chk_execution_decision CHECK (
        status IN ('PENDING', 'CANCELLED', 'ACCEPTED', 'REJECTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED')
        AND (status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (status = 'CANCELLED') = (cancellation_reason IS NOT NULL)
        AND (status IN ('ACCEPTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED')) = (accepted_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejected_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT chk_execution_quotation CHECK (
        (quotation_status IS NULL
            AND quoted_at IS NULL AND quotation_decided_at IS NULL AND quotation_rejection_reason IS NULL
            AND equipment_cost IS NULL AND labour_cost IS NULL AND tax_amount IS NULL)
        OR (quotation_status IS NOT NULL AND status IN ('ACCEPTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED') AND quoted_at IS NOT NULL
            AND equipment_cost IS NOT NULL AND equipment_cost >= 0
            AND labour_cost IS NOT NULL AND labour_cost >= 0
            AND tax_amount IS NOT NULL AND tax_amount >= 0
            AND equipment_cost + labour_cost > 0
            AND quotation_status IN ('ISSUED', 'APPROVED', 'REJECTED')
            AND (quotation_status = 'ISSUED') = (quotation_decided_at IS NULL)
            AND (quotation_status = 'REJECTED') = (quotation_rejection_reason IS NOT NULL))
    ),
    ADD CONSTRAINT chk_execution_schedule CHECK (
        (status NOT IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED') AND starts_at_utc IS NULL AND ends_at_utc IS NULL)
        OR (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED') AND quotation_status IS NOT NULL AND quotation_status = 'APPROVED'
            AND starts_at_utc IS NOT NULL AND ends_at_utc IS NOT NULL AND starts_at_utc < ends_at_utc)
    ),
    ADD CONSTRAINT chk_execution_assignment CHECK (
        technician_id IS NULL OR status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED')
    ),
    ADD CONSTRAINT chk_execution_times CHECK (
        (status IN ('IN_PROGRESS', 'COMPLETED')) = (started_at_utc IS NOT NULL)
        AND (status = 'COMPLETED') = (completed_at_utc IS NOT NULL)
        AND (started_at_utc IS NULL OR technician_id IS NOT NULL)
        AND (completed_at_utc IS NULL OR completed_at_utc >= started_at_utc)
    );
