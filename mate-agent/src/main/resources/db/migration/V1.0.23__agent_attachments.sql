CREATE TABLE IF NOT EXISTS mate_agent_attachment (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    task_id VARCHAR(64) DEFAULT NULL,
    original_name VARCHAR(256) NOT NULL,
    safe_name VARCHAR(256) NOT NULL,
    mime_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256_hex VARCHAR(64) NOT NULL,
    storage_path VARCHAR(512) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'READY',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_attach_tenant_sha ON mate_agent_attachment (tenant_id, sha256_hex);
