CREATE TABLE installation_requests (
    request_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    installation_address VARCHAR(500) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    country VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    charger_type VARCHAR(30) NOT NULL,
    preferred_installation_date DATE,
    additional_notes VARCHAR(2000),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    cancellation_reason VARCHAR(500),
    cancelled_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),

    -- A missing key permits independent submissions. Supplied keys are case-sensitive.
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin,
    CONSTRAINT uq_installation_customer_key UNIQUE (customer_id, idempotency_key),
    CONSTRAINT fk_installation_customer FOREIGN KEY (customer_id) REFERENCES customers(customer_id),
    CONSTRAINT fk_installation_company FOREIGN KEY (company_id) REFERENCES ev_companies(company_id),
    CONSTRAINT chk_installation_charger CHECK (charger_type IN ('AC', 'DC')),
    CONSTRAINT chk_installation_state CHECK (
        (status = 'PENDING' AND cancelled_at IS NULL AND cancellation_reason IS NULL)
        OR (status = 'CANCELLED' AND cancelled_at IS NOT NULL AND cancellation_reason IS NOT NULL)
    ),
    INDEX idx_installation_customer_created (customer_id, created_at, request_id),
    INDEX idx_installation_company_status (company_id, status, created_at, request_id)
);
