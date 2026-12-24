CREATE TABLE admin_timeline_access (
    access_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    request_id BIGINT NOT NULL,
    accessed_at_utc DATETIME(6) NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
    FOREIGN KEY (admin_id) REFERENCES admins(admin_id),
    FOREIGN KEY (request_id) REFERENCES installation_requests(request_id),
    INDEX idx_admin_access (admin_id, accessed_at_utc),
    INDEX idx_request_access (request_id, accessed_at_utc)
);
