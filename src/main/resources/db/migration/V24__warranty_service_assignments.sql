ALTER TABLE warranty_claim_history
 ADD technician_id BIGINT,
 ADD service_ends_at DATETIME(6),
 ADD FOREIGN KEY (technician_id) REFERENCES installation_technicians(technician_id),
 ADD INDEX idx_claim_technician_window (technician_id,scheduled_at,service_ends_at);
