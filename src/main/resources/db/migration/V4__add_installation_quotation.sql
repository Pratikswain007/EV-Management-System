-- One fixed INR quotation per installation. The request row is the lock for both decisions.
ALTER TABLE installation_requests
    ADD COLUMN equipment_cost DECIMAL(12,2),
    ADD COLUMN labour_cost DECIMAL(12,2),
    ADD COLUMN tax_amount DECIMAL(12,2),
    ADD COLUMN quotation_status VARCHAR(30),
    ADD COLUMN quoted_at DATETIME(6),
    ADD COLUMN quotation_decided_at DATETIME(6),
    ADD COLUMN quotation_rejection_reason VARCHAR(500),
    ADD CONSTRAINT chk_installation_quotation CHECK (
        (quotation_status IS NULL
            AND quoted_at IS NULL AND quotation_decided_at IS NULL AND quotation_rejection_reason IS NULL
            AND equipment_cost IS NULL AND labour_cost IS NULL AND tax_amount IS NULL)
        OR (quotation_status IS NOT NULL AND status = 'ACCEPTED' AND quoted_at IS NOT NULL
            AND equipment_cost IS NOT NULL AND equipment_cost >= 0
            AND labour_cost IS NOT NULL AND labour_cost >= 0
            AND tax_amount IS NOT NULL AND tax_amount >= 0
            AND equipment_cost + labour_cost > 0
            AND quotation_status IN ('ISSUED', 'APPROVED', 'REJECTED')
            AND (quotation_status = 'ISSUED') = (quotation_decided_at IS NULL)
            AND (quotation_status = 'REJECTED') = (quotation_rejection_reason IS NOT NULL))
    );
