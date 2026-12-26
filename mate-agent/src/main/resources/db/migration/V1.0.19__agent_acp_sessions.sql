CREATE TABLE IF NOT EXISTS mate_agent_acp_session (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    client_name VARCHAR(128) NOT NULL,
    client_version VARCHAR(64) DEFAULT NULL,
    agent_code VARCHAR(64) NOT NULL,
    linked_task_id VARCHAR(64) DEFAULT NULL,
    protocol_version VARCHAR(32) NOT NULL DEFAULT '1.0',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIALIZED',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_acp_tenant ON mate_agent_acp_session (tenant_id, status);
