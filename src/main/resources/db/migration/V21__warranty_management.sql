CREATE TABLE warranty_plans (
    plan_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    provider VARCHAR(120) NOT NULL,
    plan_name VARCHAR(120) NOT NULL,
    months INT NOT NULL CHECK (months BETWEEN 1 AND 600),
    price_inr DECIMAL(12,2) NOT NULL CHECK (price_inr >= 0),
    coverage VARCHAR(2000) NOT NULL,
    exclusions VARCHAR(2000) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (company_id) REFERENCES ev_companies(company_id),
    UNIQUE (company_id,provider,plan_name)
);

CREATE TABLE charger_warranties (
    warranty_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    asset_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    starts_on DATE NOT NULL,
    expires_on DATE NOT NULL,
    state VARCHAR(12) NOT NULL DEFAULT 'VALID' CHECK (state IN ('VALID','SUSPENDED','CANCELLED')),
    version BIGINT NOT NULL DEFAULT 0,
    next_notice DATE,
    FOREIGN KEY (asset_id) REFERENCES installed_chargers(asset_id),
    FOREIGN KEY (plan_id) REFERENCES warranty_plans(plan_id),
    CHECK (expires_on >= starts_on),
    INDEX idx_coverage (asset_id,plan_id,starts_on,expires_on),
    INDEX idx_notice (next_notice,warranty_id)
);

CREATE TABLE warranty_history (
    entry_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    warranty_id BIGINT NOT NULL,
    actor VARCHAR(64) NOT NULL,
    action_name VARCHAR(32) NOT NULL,
    reason VARCHAR(500),
    starts_on DATE NOT NULL,
    expires_on DATE NOT NULL,
    occurred_at DATETIME(6) DEFAULT (UTC_TIMESTAMP(6)) NOT NULL,
    FOREIGN KEY (warranty_id) REFERENCES charger_warranties(warranty_id),
    INDEX idx_warranty_history (warranty_id,entry_id)
);

CREATE VIEW warranty_details AS
SELECT w.*,p.provider,p.plan_name,p.coverage,p.exclusions,a.serial_number,r.company_id,r.customer_id,
    CASE WHEN w.state<>'VALID' THEN w.state WHEN UTC_DATE()>w.expires_on THEN 'EXPIRED'
         WHEN a.status<>'ACTIVE' THEN 'SUSPENDED' WHEN UTC_DATE()<w.starts_on THEN 'PENDING'
         ELSE 'ACTIVE' END AS coverage_status
FROM charger_warranties w JOIN warranty_plans p USING(plan_id)
JOIN installed_chargers a USING(asset_id) JOIN installation_requests r USING(request_id);
