CREATE TABLE IF NOT EXISTS mate_agent_security_audit (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    actor_id VARCHAR(64) DEFAULT NULL,
    event_type VARCHAR(64) NOT NULL,
    resource_type VARCHAR(64) DEFAULT NULL,
    resource_id VARCHAR(64) DEFAULT NULL,
    severity VARCHAR(16) NOT NULL DEFAULT 'INFO',
    redacted_payload TEXT,
    dlp_hits INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_sec_audit_tenant ON mate_agent_security_audit (tenant_id, severity, created_at);
