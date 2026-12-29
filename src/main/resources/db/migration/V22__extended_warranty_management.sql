CREATE TABLE warranty_policies (
 company_id BIGINT PRIMARY KEY,
 extension_days INT NOT NULL, renewal_days INT NOT NULL, max_years INT NOT NULL,
 inspect_extension BOOLEAN NOT NULL, inspect_renewal BOOLEAN NOT NULL,
 approval_days INT NOT NULL, inspection_days INT NOT NULL,
 FOREIGN KEY(company_id) REFERENCES ev_companies(company_id)
);

-- Family is immutable once assigned. Existing plans share GENERAL by default.
ALTER TABLE warranty_plans ADD family VARCHAR(40) NOT NULL DEFAULT 'GENERAL',
 ADD sell_extension BOOLEAN NOT NULL DEFAULT FALSE, ADD sell_renewal BOOLEAN NOT NULL DEFAULT FALSE,
 ADD configured BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE warranty_requests (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 original_id BIGINT NOT NULL, asset_id BIGINT NOT NULL, company_id BIGINT NOT NULL, customer_id BIGINT NOT NULL,
 plan_id BIGINT NOT NULL, family VARCHAR(40) NOT NULL,
 kind VARCHAR(12) NOT NULL, status VARCHAR(32) NOT NULL,
 request_key VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 inspection_required BOOLEAN NOT NULL, scheduled_at DATETIME, passed_on DATE,
 due_on DATE, warned BOOLEAN DEFAULT FALSE NOT NULL,
 price_paise BIGINT NOT NULL CHECK(price_paise>0), months INT NOT NULL,
 coverage VARCHAR(2000) NOT NULL, exclusions VARCHAR(2000) NOT NULL,
 successor_id BIGINT UNIQUE, version BIGINT NOT NULL DEFAULT 0,
 created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 open_family VARCHAR(40) GENERATED ALWAYS AS
 (IF(status IN ('CANCELLED','REJECTED','EXPIRED','INSPECTION_FAILED','REFUNDED','ISSUED'),NULL,family)) STORED,
 UNIQUE(customer_id,request_key), UNIQUE(asset_id,open_family),
 INDEX(company_id,id), INDEX(status,due_on),
 FOREIGN KEY(original_id) REFERENCES charger_warranties(warranty_id),
 FOREIGN KEY(successor_id) REFERENCES charger_warranties(warranty_id),
 FOREIGN KEY(asset_id) REFERENCES installed_chargers(asset_id),
 FOREIGN KEY(plan_id) REFERENCES warranty_plans(plan_id),
 FOREIGN KEY(customer_id) REFERENCES customers(customer_id),
 FOREIGN KEY(company_id) REFERENCES ev_companies(company_id)
);

CREATE TABLE warranty_request_history (
 entry_id BIGINT AUTO_INCREMENT PRIMARY KEY, warranty_request_id BIGINT NOT NULL,
 actor VARCHAR(100) NOT NULL, status VARCHAR(32) NOT NULL, reason VARCHAR(500),
 occurred_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 FOREIGN KEY(warranty_request_id) REFERENCES warranty_requests(id)
);

ALTER TABLE invoices ADD collection_closed BOOLEAN NOT NULL DEFAULT FALSE, ADD purpose VARCHAR(20) NOT NULL DEFAULT 'INSTALLATION',
 ADD warranty_request_id BIGINT, ADD commission_bps INT NOT NULL DEFAULT 0,
 ADD CONSTRAINT fk_invoice_warranty FOREIGN KEY(warranty_request_id) REFERENCES warranty_requests(id),
 ADD UNIQUE(warranty_request_id,purpose),
 ADD CHECK(commission_bps BETWEEN 0 AND 10000),
 ADD CHECK((purpose='INSTALLATION' AND warranty_request_id IS NULL) OR
 (purpose IN ('EXTENSION','RENEWAL','INSPECTION') AND warranty_request_id IS NOT NULL)),
 MODIFY active_request BIGINT GENERATED ALWAYS AS
 (IF(cancelled_at_utc IS NULL AND purpose='INSTALLATION',request_id,NULL)) STORED;

ALTER TABLE invoice_items DROP CHECK invoice_items_chk_1,
 ADD CHECK(category IN ('EQUIPMENT','LABOUR','TAX','EXTENSION','RENEWAL','INSPECTION'));

CREATE VIEW warranty_revenue AS
 SELECT i.invoice_id,i.company_id,i.warranty_request_id,i.purpose,i.commission_bps,
 t.captured_paise,t.refunded_paise,t.captured_paise-t.refunded_paise AS net_paise,
 ROUND((t.captured_paise-t.refunded_paise)*i.commission_bps/10000,0) AS commission_paise
 FROM invoices i JOIN invoice_payment_totals t USING(invoice_id) WHERE i.warranty_request_id IS NOT NULL;

CREATE VIEW warranty_windows AS
SELECT w.warranty_id,w.asset_id,w.company_id,w.customer_id,p.family,w.expires_on,
 IF(w.expires_on<UTC_DATE(),'RENEWAL','EXTENSION') AS kind,
 IF(w.expires_on<UTC_DATE(),COALESCE(b.inspect_renewal,1),COALESCE(b.inspect_extension,0)) AS inspection,
 COALESCE(b.approval_days,7) AS approval_days,COALESCE(b.inspection_days,30) AS inspection_days,
 IF(w.expires_on<UTC_DATE(),DATE_ADD(w.expires_on,INTERVAL COALESCE(b.renewal_days,180) DAY),w.expires_on) AS cutoff,
 CASE
 WHEN c.status<>'ACTIVE' OR c.verification_status<>'VERIFIED' THEN 'COMPANY_UNAVAILABLE'
 WHEN a.status<>'ACTIVE' OR w.coverage_status NOT IN ('ACTIVE','EXPIRED') THEN 'INACTIVE'
 WHEN UTC_DATE()>DATE_ADD(DATE(a.installed_at_utc),INTERVAL COALESCE(b.max_years,10) YEAR) THEN 'AGE_LIMIT'
 WHEN DATEDIFF(w.expires_on,UTC_DATE())>COALESCE(b.extension_days,90) THEN 'TOO_EARLY'
 WHEN DATEDIFF(UTC_DATE(),w.expires_on)>COALESCE(b.renewal_days,180) THEN 'TOO_LATE'
 WHEN EXISTS (SELECT 1 FROM charger_warranties x JOIN warranty_plans y ON y.plan_id=x.plan_id
   WHERE x.asset_id=w.asset_id AND y.family=p.family AND x.state<>'CANCELLED'
   AND x.warranty_id<>w.warranty_id AND x.expires_on>w.expires_on) THEN 'SUCCESSOR_EXISTS'
 ELSE 'ELIGIBLE' END AS eligibility
FROM warranty_details w JOIN warranty_plans p ON p.plan_id=w.plan_id
 JOIN installed_chargers a ON a.asset_id=w.asset_id JOIN ev_companies c ON c.company_id=w.company_id
 LEFT JOIN warranty_policies b ON b.company_id=w.company_id;
