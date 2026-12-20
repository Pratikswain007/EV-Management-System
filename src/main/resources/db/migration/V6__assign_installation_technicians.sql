CREATE TABLE installation_technicians (
    technician_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    employee_code VARCHAR(40) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_technician_company FOREIGN KEY (company_id) REFERENCES ev_companies(company_id),
    CONSTRAINT uq_company_employee UNIQUE (company_id, employee_code),
    CONSTRAINT uq_company_technician UNIQUE (company_id, technician_id)
);

ALTER TABLE installation_requests
    ADD COLUMN technician_id BIGINT,
    ADD INDEX idx_technician_window (technician_id, starts_at_utc, ends_at_utc),
    ADD CONSTRAINT fk_request_technician FOREIGN KEY (company_id, technician_id)
        REFERENCES installation_technicians(company_id, technician_id),
    ADD CONSTRAINT chk_request_assignment CHECK (technician_id IS NULL OR status = 'SCHEDULED');
