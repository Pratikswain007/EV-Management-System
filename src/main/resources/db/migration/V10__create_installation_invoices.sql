CREATE TABLE invoices (
    invoice_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    report_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    company_name VARCHAR(200) NOT NULL,
    gst_number VARCHAR(15),
    customer_name VARCHAR(201) NOT NULL,
    service_address VARCHAR(850) NOT NULL,
    currency CHAR(3) NOT NULL,
    draft_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at_utc DATETIME(6) NOT NULL,
    invoice_number VARCHAR(32) UNIQUE,
    issue_date DATE,
    due_date DATE,
    cancelled_at_utc DATETIME(6),
    active_request BIGINT GENERATED ALWAYS AS
        (CASE WHEN cancelled_at_utc IS NULL THEN request_id END) STORED,
    UNIQUE (active_request),
    UNIQUE (request_id, draft_key),
    INDEX idx_issuer_history (company_id, invoice_id),
    INDEX idx_buyer_history (customer_id, invoice_id),
    FOREIGN KEY (request_id) REFERENCES installation_requests(request_id),
    FOREIGN KEY (report_id) REFERENCES installation_completion_reports(report_id),
    FOREIGN KEY (company_id) REFERENCES ev_companies(company_id),
    FOREIGN KEY (customer_id) REFERENCES customers(customer_id),
    CHECK (currency = 'INR'),
    CHECK ((issue_date IS NULL AND due_date IS NULL AND invoice_number IS NULL)
        OR (issue_date IS NOT NULL AND due_date IS NOT NULL AND due_date >= issue_date
            AND invoice_number IS NOT NULL AND cancelled_at_utc IS NULL))
);

CREATE TABLE invoice_items (
    invoice_id BIGINT NOT NULL,
    category VARCHAR(20) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (invoice_id, category),
    FOREIGN KEY (invoice_id) REFERENCES invoices(invoice_id),
    CHECK (category IN ('EQUIPMENT','LABOUR','TAX')),
    CHECK (amount >= 0)
);
