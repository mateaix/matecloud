CREATE TABLE IF NOT EXISTS mate_agent_release (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    task_id VARCHAR(64) DEFAULT NULL,
    approval_id VARCHAR(64) DEFAULT NULL,
    service_name VARCHAR(128) NOT NULL,
    target_version VARCHAR(64) NOT NULL,
    stable_version VARCHAR(64) NOT NULL DEFAULT 'stable',
    canary_weight INT NOT NULL DEFAULT 10,
    status VARCHAR(32) NOT NULL DEFAULT 'PREFLIGHT',
    preflight_summary VARCHAR(1024) DEFAULT NULL,
    previous_rule_json TEXT,
    applied_rule_json TEXT,
    slo_error_rate_max DOUBLE NOT NULL DEFAULT 0.02,
    slo_p99_ms_max DOUBLE NOT NULL DEFAULT 500.0,
    observation_window_sec INT NOT NULL DEFAULT 300,
    observed_error_rate DOUBLE DEFAULT NULL,
    observed_p99_ms DOUBLE DEFAULT NULL,
    observed_qps DOUBLE DEFAULT NULL,
    rollback_reason VARCHAR(512) DEFAULT NULL,
    started_at TIMESTAMP DEFAULT NULL,
    finished_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_release_tenant ON mate_agent_release (tenant_id, status);
CREATE INDEX idx_mate_agent_release_task ON mate_agent_release (task_id, created_at);
