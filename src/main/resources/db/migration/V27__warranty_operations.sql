CREATE TABLE api_request_limits (
 actor VARCHAR(64) NOT NULL,
 category VARCHAR(16) NOT NULL,
 minute_start BIGINT NOT NULL,
 hits INT NOT NULL,
 PRIMARY KEY(actor,category,minute_start),
 INDEX idx_limit_expiry(minute_start)
);

CREATE TABLE warranty_operations_log (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 actor VARCHAR(64) NOT NULL,
 action_name VARCHAR(64) NOT NULL,
 affected BIGINT NOT NULL,
 occurred_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 INDEX idx_ops_time(occurred_at)
);

CREATE TABLE warranty_worker_health (
 worker VARCHAR(40) PRIMARY KEY,
 last_success DATETIME(6) NOT NULL
);

CREATE TABLE warranty_alerts (
 category VARCHAR(48) PRIMARY KEY,
 affected BIGINT NOT NULL DEFAULT 0,
 last_sent DATETIME(6)
);
