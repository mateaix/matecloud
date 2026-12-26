CREATE TABLE IF NOT EXISTS mate_agent_control_op (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    operator_id VARCHAR(64) DEFAULT NULL,
    utterance TEXT NOT NULL,
    intent_action VARCHAR(64) NOT NULL,
    risk_level VARCHAR(16) NOT NULL DEFAULT 'L0',
    params_json TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL',
    result_summary VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_ctrl_tenant ON mate_agent_control_op (tenant_id, created_at);
