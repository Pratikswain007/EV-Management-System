CREATE TABLE warranty_claim_document_content (
 claim_id BIGINT NOT NULL,
 sha256 CHAR(64) NOT NULL,
 content LONGBLOB NOT NULL,
 PRIMARY KEY (claim_id,sha256),
 FOREIGN KEY (claim_id,sha256) REFERENCES warranty_claim_documents(claim_id,sha256)
);
