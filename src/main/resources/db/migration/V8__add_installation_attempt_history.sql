CREATE TABLE installation_attempts (
    attempt_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    attempt_number INT NOT NULL,
    technician_id BIGINT,
    scheduled_start_utc DATETIME(6) NOT NULL,
    scheduled_end_utc DATETIME(6) NOT NULL,
    started_at_utc DATETIME(6),
    ended_at_utc DATETIME(6) NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    reason_code VARCHAR(50),
    remarks VARCHAR(1000),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE (request_id, attempt_number),
    FOREIGN KEY (request_id) REFERENCES installation_requests(request_id),
    FOREIGN KEY (technician_id) REFERENCES installation_technicians(technician_id),
    CHECK (attempt_number > 0 AND scheduled_start_utc < scheduled_end_utc),
    CHECK (outcome IN ('MISSED','FAILED','COMPLETED','RESCHEDULED')),
    CHECK ((outcome IN ('MISSED','FAILED')) = (reason_code IS NOT NULL)),
    CHECK ((outcome IN ('FAILED','COMPLETED')) = (started_at_utc IS NOT NULL)),
    CHECK (started_at_utc IS NULL OR (technician_id IS NOT NULL AND started_at_utc <= ended_at_utc)),
    CHECK (outcome <> 'MISSED' OR ended_at_utc >= scheduled_start_utc)
);

INSERT INTO installation_attempts (request_id, attempt_number, technician_id, scheduled_start_utc,
    scheduled_end_utc, started_at_utc, ended_at_utc, outcome)
SELECT request_id, 1, technician_id, starts_at_utc, ends_at_utc, started_at_utc, completed_at_utc, status
FROM installation_requests WHERE status = 'COMPLETED';

ALTER TABLE installation_requests
    DROP CHECK chk_execution_decision,
    DROP CHECK chk_execution_quotation,
    ADD COLUMN attempt_number INT NOT NULL DEFAULT 1,
    ADD CONSTRAINT chk_attempt_decision CHECK (
        status IN ('PENDING', 'CANCELLED', 'ACCEPTED', 'REJECTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'MISSED')
        AND (status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (status = 'CANCELLED') = (cancellation_reason IS NOT NULL)
        AND (status IN ('ACCEPTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'MISSED')) = (accepted_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejected_at IS NOT NULL)
        AND (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    ADD CONSTRAINT chk_attempt_quotation CHECK (
        (quotation_status IS NULL
            AND quoted_at IS NULL AND quotation_decided_at IS NULL AND quotation_rejection_reason IS NULL
            AND equipment_cost IS NULL AND labour_cost IS NULL AND tax_amount IS NULL)
        OR (quotation_status IS NOT NULL AND status IN ('ACCEPTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'FAILED', 'MISSED') AND quoted_at IS NOT NULL
            AND equipment_cost IS NOT NULL AND equipment_cost >= 0
            AND labour_cost IS NOT NULL AND labour_cost >= 0
            AND tax_amount IS NOT NULL AND tax_amount >= 0
            AND equipment_cost + labour_cost > 0
            AND quotation_status IN ('ISSUED', 'APPROVED', 'REJECTED')
            AND (quotation_status = 'ISSUED') = (quotation_decided_at IS NULL)
            AND (quotation_status = 'REJECTED') = (quotation_rejection_reason IS NOT NULL))
    ),
    ADD CONSTRAINT chk_attempt_state CHECK (
        attempt_number > 0 AND (status NOT IN ('MISSED','FAILED')
            OR (quotation_status IS NOT NULL AND quotation_status = 'APPROVED'))
    );
