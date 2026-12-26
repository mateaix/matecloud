CREATE TABLE IF NOT EXISTS mate_agent_browser_session (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    task_id VARCHAR(64) DEFAULT NULL,
    title VARCHAR(128) NOT NULL,
    start_url VARCHAR(512) NOT NULL,
    cdp_endpoint VARCHAR(512) DEFAULT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    viewport VARCHAR(32) NOT NULL DEFAULT '1440x900',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_browser_tenant ON mate_agent_browser_session (tenant_id, status);

CREATE TABLE IF NOT EXISTS mate_agent_browser_action (
    id VARCHAR(64) NOT NULL,
    session_id VARCHAR(64) NOT NULL,
    seq_no INT NOT NULL,
    action_type VARCHAR(32) NOT NULL,
    selector VARCHAR(512) DEFAULT NULL,
    target_url VARCHAR(512) DEFAULT NULL,
    input_value_masked VARCHAR(512) DEFAULT NULL,
    note VARCHAR(256) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_browser_action_sid ON mate_agent_browser_action (session_id, seq_no);
