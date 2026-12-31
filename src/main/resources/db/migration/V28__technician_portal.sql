CREATE TABLE technician_accounts (
 technician_id BIGINT PRIMARY KEY,
 email VARCHAR(255) NOT NULL UNIQUE,
 invitation_hash CHAR(64) UNIQUE,
 expires_at DATETIME(6),
 password_hash VARCHAR(255),
 activated_at DATETIME(6),
 phone VARCHAR(20), address VARCHAR(500), qualification VARCHAR(200),
 experience_years INT, designation VARCHAR(100), joined_on DATE,
 availability VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE',
 FOREIGN KEY (technician_id) REFERENCES installation_technicians(technician_id)
);
CREATE TABLE technician_skills (
 technician_id BIGINT NOT NULL, skill VARCHAR(40) NOT NULL,
 PRIMARY KEY(technician_id,skill),
 FOREIGN KEY (technician_id) REFERENCES installation_technicians(technician_id)
);
CREATE TABLE technician_shifts (
 technician_id BIGINT NOT NULL, starts_at DATETIME NOT NULL, ends_at DATETIME NOT NULL,
 PRIMARY KEY(technician_id,starts_at), CHECK(ends_at>starts_at),
 FOREIGN KEY (technician_id) REFERENCES installation_technicians(technician_id)
);
CREATE TABLE technician_jobs (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, company_id BIGINT NOT NULL, technician_id BIGINT NOT NULL,
 kind VARCHAR(32) NOT NULL, source_id BIGINT NOT NULL, starts_at DATETIME(6) NOT NULL, ends_at DATETIME(6) NOT NULL,
 deadline DATETIME(6) NOT NULL, status VARCHAR(24) NOT NULL, version BIGINT NOT NULL DEFAULT 0,
 current_source BIGINT GENERATED ALWAYS AS
 (IF(status IN ('OFFERED','ACCEPTED','ON_THE_WAY','CHECKED_IN','IN_PROGRESS'),source_id,NULL)) STORED,
 UNIQUE(kind,current_source), INDEX(technician_id,starts_at,ends_at), INDEX(status,deadline),
 INDEX(company_id,id), CHECK(ends_at>starts_at),
 FOREIGN KEY(company_id,technician_id) REFERENCES installation_technicians(company_id,technician_id)
);
CREATE TABLE technician_job_history (
 job_id BIGINT NOT NULL, version BIGINT NOT NULL, actor VARCHAR(100) NOT NULL,
 status VARCHAR(24) NOT NULL, reason VARCHAR(500), occurred_at DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
 PRIMARY KEY(job_id,version), FOREIGN KEY(job_id) REFERENCES technician_jobs(id)
);
CREATE VIEW active_technician_accounts AS
 SELECT a.technician_id,a.email,a.password_hash,t.company_id FROM technician_accounts a
 JOIN installation_technicians t USING(technician_id) JOIN ev_companies c ON c.company_id=t.company_id
 WHERE t.active=1 AND a.activated_at IS NOT NULL AND c.status='ACTIVE' AND c.verification_status='VERIFIED';
