CREATE TABLE payment_cases (
    case_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    kind VARCHAR(8) NOT NULL CHECK (kind IN ('ORDER','REFUND')),
    receipt VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    admin_id BIGINT NOT NULL,
    FOREIGN KEY (admin_id) REFERENCES admins(admin_id),
    initial_reason VARCHAR(48) NOT NULL,
    claimed_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    closed_at DATETIME(6),
    recheck_after DATETIME(6),
    generation BIGINT NOT NULL DEFAULT 0,
    UNIQUE (kind, receipt),
    INDEX idx_case_recheck (closed_at,recheck_after)
);
CREATE TABLE payment_case_history (
    entry_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id BIGINT NOT NULL,
    admin_id BIGINT,
    action VARCHAR(48) NOT NULL,
    note VARCHAR(1000),
    recorded_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    FOREIGN KEY (case_id) REFERENCES payment_cases(case_id),
    FOREIGN KEY (admin_id) REFERENCES admins(admin_id),
    INDEX idx_case_history (case_id, entry_id)
);
