CREATE TABLE warranty_plan_coverage_rules (
 plan_id BIGINT NOT NULL, component VARCHAR(64) NOT NULL, category VARCHAR(48) NOT NULL,
 covered BOOLEAN NOT NULL, PRIMARY KEY(plan_id,component,category),
 FOREIGN KEY(plan_id) REFERENCES warranty_plans(plan_id)
);

CREATE TABLE warranty_claims (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 warranty_id BIGINT NOT NULL, asset_id BIGINT NOT NULL, request_id BIGINT NOT NULL,
 customer_id BIGINT NOT NULL, company_id BIGINT NOT NULL,
 category VARCHAR(48) NOT NULL, component VARCHAR(64) NOT NULL, incident_date DATE NOT NULL,
 description VARCHAR(2000) NOT NULL, usage_details VARCHAR(1000), error_code VARCHAR(100),
 request_key VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 status VARCHAR(40) NOT NULL DEFAULT 'SUBMITTED', decision VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
 version BIGINT NOT NULL DEFAULT 0, due_at DATETIME(6), warned BOOLEAN NOT NULL DEFAULT FALSE,
 created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)), resolved_at DATETIME(6),
 dispute_until DATETIME(6), inspection_done BOOLEAN NOT NULL DEFAULT FALSE,
 refund_due BOOLEAN NOT NULL DEFAULT FALSE, accepted BOOLEAN NOT NULL DEFAULT FALSE,
 payable BIGINT NOT NULL DEFAULT 0 CHECK(payable>=0), replacement BOOLEAN NOT NULL DEFAULT FALSE,
 successor_asset BIGINT UNIQUE,
 UNIQUE(customer_id,request_key), UNIQUE(asset_id,incident_date,component),
 INDEX(company_id,status,id), INDEX(customer_id,status,id), INDEX(status,due_at), INDEX(created_at),
 FOREIGN KEY(warranty_id) REFERENCES charger_warranties(warranty_id),
 FOREIGN KEY(asset_id) REFERENCES installed_chargers(asset_id),
 FOREIGN KEY(successor_asset) REFERENCES installed_chargers(asset_id),
 FOREIGN KEY(request_id) REFERENCES installation_requests(request_id),
 FOREIGN KEY(customer_id) REFERENCES customers(customer_id),
 FOREIGN KEY(company_id) REFERENCES ev_companies(company_id)
);

-- Each inspection, quote and service step is an immutable versioned event.
CREATE TABLE warranty_claim_history (
 claim_id BIGINT NOT NULL, version BIGINT NOT NULL, actor VARCHAR(100) NOT NULL,
 action_name VARCHAR(48) NOT NULL, status VARCHAR(40) NOT NULL, reason VARCHAR(1000) NOT NULL,
 decision VARCHAR(24) NOT NULL, scheduled_at DATETIME(6), parts_paise BIGINT, labour_paise BIGINT,
 payable BIGINT NOT NULL, notes VARCHAR(2000), occurred_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 PRIMARY KEY(claim_id,version), FOREIGN KEY(claim_id) REFERENCES warranty_claims(id)
);
CREATE TABLE warranty_claim_documents (
 claim_id BIGINT NOT NULL, uploader VARCHAR(100) NOT NULL, kind VARCHAR(40) NOT NULL,
 file_name VARCHAR(150) NOT NULL, mime VARCHAR(40) NOT NULL, bytes BIGINT NOT NULL CHECK(bytes>0),
 sha256 CHAR(64) NOT NULL, uploaded_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 verification VARCHAR(16) NOT NULL DEFAULT 'UNVERIFIED',
 PRIMARY KEY(claim_id,sha256), FOREIGN KEY(claim_id) REFERENCES warranty_claims(id)
);
CREATE TABLE warranty_claim_risk_flags (
 claim_id BIGINT NOT NULL, flag VARCHAR(48) NOT NULL, created_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 PRIMARY KEY(claim_id,flag), FOREIGN KEY(claim_id) REFERENCES warranty_claims(id)
);
CREATE TABLE warranty_claim_transfers (
 claim_id BIGINT NOT NULL, original_id BIGINT PRIMARY KEY, successor_id BIGINT NOT NULL UNIQUE,
 FOREIGN KEY(claim_id) REFERENCES warranty_claims(id),
 FOREIGN KEY(original_id) REFERENCES charger_warranties(warranty_id),
 FOREIGN KEY(successor_id) REFERENCES charger_warranties(warranty_id)
);

ALTER TABLE invoices DROP CHECK invoices_chk_4,
 ADD claim_id BIGINT, ADD FOREIGN KEY(claim_id) REFERENCES warranty_claims(id),
 ADD UNIQUE(claim_id,purpose),
 ADD CHECK((purpose='INSTALLATION' AND warranty_request_id IS NULL AND claim_id IS NULL)
 OR (purpose IN ('EXTENSION','RENEWAL','INSPECTION') AND warranty_request_id IS NOT NULL AND claim_id IS NULL)
 OR (purpose IN ('CLAIM_INSPECTION','CLAIM_REPAIR','CLAIM_REPLACEMENT') AND claim_id IS NOT NULL AND warranty_request_id IS NULL));
ALTER TABLE invoice_items DROP CHECK invoice_items_chk_3,
 ADD CHECK(category IN ('EQUIPMENT','LABOUR','TAX','EXTENSION','RENEWAL','INSPECTION','CLAIM_INSPECTION','CLAIM_REPAIR','CLAIM_REPLACEMENT'));

CREATE VIEW claim_charges AS
 SELECT i.claim_id,i.invoice_id,i.purpose,i.collection_closed,i.commission_bps,
 CAST(x.amount*100 AS SIGNED) AS amount,
 COALESCE(t.captured_paise,0) AS captured,COALESCE(t.refunded_paise,0) AS refunded,
 EXISTS(SELECT 1 FROM payment_orders o JOIN payments p USING(gateway_order_id)
 JOIN refunds f USING(payment_id) WHERE o.invoice_id=i.invoice_id AND f.state IN ('REQUESTED','PENDING')) AS pending
 FROM invoices i JOIN invoice_items x USING(invoice_id) LEFT JOIN invoice_payment_totals t USING(invoice_id)
 WHERE i.claim_id IS NOT NULL;
