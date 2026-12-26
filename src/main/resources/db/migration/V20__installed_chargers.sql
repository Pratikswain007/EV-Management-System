CREATE TABLE installed_chargers (
    asset_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id BIGINT NOT NULL,
    report_id BIGINT NOT NULL,
    predecessor_id BIGINT UNIQUE,
    manufacturer VARCHAR(100) NOT NULL,
    model VARCHAR(100) NOT NULL,
    serial_number VARCHAR(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_ci NOT NULL UNIQUE,
    installed_at_utc DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    version BIGINT NOT NULL DEFAULT 0,
    active_request BIGINT GENERATED ALWAYS AS (IF(status='ACTIVE',request_id,NULL)) STORED UNIQUE,
    original_request BIGINT GENERATED ALWAYS AS (IF(predecessor_id IS NULL,request_id,NULL)) STORED UNIQUE,
    FOREIGN KEY (request_id) REFERENCES installation_requests(request_id),
    FOREIGN KEY (report_id) REFERENCES installation_completion_reports(report_id),
    FOREIGN KEY (predecessor_id) REFERENCES installed_chargers(asset_id),
    CHECK (status IN ('ACTIVE','REPLACED','DECOMMISSIONED')),
    INDEX idx_asset_request (request_id,asset_id)
);

CREATE TABLE charger_history (
    entry_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    asset_id BIGINT NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    actor VARCHAR(64) NOT NULL,
    reason VARCHAR(500),
    manufacturer VARCHAR(100) NOT NULL,
    model VARCHAR(100) NOT NULL,
    serial_number VARCHAR(128) NOT NULL,
    occurred_at_utc DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    FOREIGN KEY (asset_id) REFERENCES installed_chargers(asset_id),
    INDEX idx_asset_history (asset_id,entry_id)
);
