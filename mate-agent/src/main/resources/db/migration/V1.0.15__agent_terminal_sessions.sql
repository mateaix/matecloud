CREATE TABLE IF NOT EXISTS mate_agent_terminal_session (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    workspace_id VARCHAR(64) DEFAULT NULL,
    title VARCHAR(128) NOT NULL,
    shell_kind VARCHAR(32) NOT NULL DEFAULT 'sandbox',
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    history_json TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_term_tenant ON mate_agent_terminal_session (tenant_id, status);
