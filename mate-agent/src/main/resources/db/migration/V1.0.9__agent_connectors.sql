CREATE TABLE IF NOT EXISTS mate_agent_connector (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    kind VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'custom',
    auth_kind VARCHAR(32) NOT NULL DEFAULT 'API_KEY',
    mcp_mode VARCHAR(32) NOT NULL DEFAULT 'REMOTE',
    endpoint_url VARCHAR(512) DEFAULT NULL,
    encrypted_credentials TEXT,
    allowed_tools_json TEXT,
    enabled INT NOT NULL DEFAULT 1,
    last_probe_status VARCHAR(32) DEFAULT 'UNPROBED',
    last_probe_message VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_connector_tenant ON mate_agent_connector (tenant_id, kind);
