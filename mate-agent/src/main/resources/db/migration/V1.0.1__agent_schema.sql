CREATE TABLE IF NOT EXISTS mate_agent_profile (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    name_en VARCHAR(128) DEFAULT NULL,
    kind VARCHAR(16) NOT NULL DEFAULT 'EXPERT',
    role_type VARCHAR(32) NOT NULL DEFAULT 'GENERAL',
    description VARCHAR(512) DEFAULT NULL,
    icon VARCHAR(64) DEFAULT 'Bot',
    model_code VARCHAR(128) DEFAULT NULL,
    system_prompt TEXT,
    hitl_policy VARCHAR(32) NOT NULL DEFAULT 'PLAN_FIRST',
    risk_ceiling VARCHAR(8) NOT NULL DEFAULT 'L2',
    tool_allowlist_json TEXT,
    member_ids_json TEXT,
    enabled INT NOT NULL DEFAULT 1,
    built_in INT NOT NULL DEFAULT 0,
    sort INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_mate_agent_profile_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS mate_agent_task (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    owner_id VARCHAR(64) DEFAULT NULL,
    owner_name VARCHAR(128) DEFAULT NULL,
    agent_id VARCHAR(64) NOT NULL,
    agent_code VARCHAR(64) NOT NULL,
    agent_kind VARCHAR(16) NOT NULL DEFAULT 'EXPERT',
    title VARCHAR(256) NOT NULL,
    goal TEXT,
    thread_id VARCHAR(64) DEFAULT NULL,
    mode VARCHAR(16) NOT NULL DEFAULT 'PLAN',
    hitl_policy VARCHAR(32) NOT NULL DEFAULT 'PLAN_FIRST',
    status VARCHAR(32) NOT NULL DEFAULT 'PLANNING',
    plan_markdown TEXT,
    max_steps INT NOT NULL DEFAULT 20,
    current_step INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 3,
    retry_count INT NOT NULL DEFAULT 0,
    token_budget INT NOT NULL DEFAULT 64000,
    tokens_used INT NOT NULL DEFAULT 0,
    summary TEXT,
    error_message TEXT,
    started_at TIMESTAMP DEFAULT NULL,
    finished_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_task_tenant_status ON mate_agent_task (tenant_id, status);
CREATE INDEX idx_mate_agent_task_owner ON mate_agent_task (owner_id, created_at);

CREATE TABLE IF NOT EXISTS mate_agent_step (
    id VARCHAR(64) NOT NULL,
    task_id VARCHAR(64) NOT NULL,
    step_no INT NOT NULL,
    speaker_agent_id VARCHAR(64) DEFAULT NULL,
    speaker_name VARCHAR(128) DEFAULT NULL,
    kind VARCHAR(24) NOT NULL,
    tool_name VARCHAR(128) DEFAULT NULL,
    risk_level VARCHAR(8) DEFAULT NULL,
    input_json TEXT,
    content_summary TEXT,
    artifact_json LONGTEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'SUCCEEDED',
    latency_ms BIGINT NOT NULL DEFAULT 0,
    token_cost INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_step_task ON mate_agent_step (task_id, step_no);

CREATE TABLE IF NOT EXISTS mate_agent_approval (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    task_id VARCHAR(64) NOT NULL,
    step_id VARCHAR(64) DEFAULT NULL,
    agent_id VARCHAR(64) DEFAULT NULL,
    tool_name VARCHAR(128) NOT NULL,
    risk_level VARCHAR(8) NOT NULL,
    title VARCHAR(256) NOT NULL,
    summary TEXT,
    payload_json TEXT,
    rollback_plan TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    decided_by VARCHAR(64) DEFAULT NULL,
    decision_comment VARCHAR(512) DEFAULT NULL,
    decided_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_approval_task ON mate_agent_approval (task_id, status);
CREATE INDEX idx_mate_agent_approval_tenant_status ON mate_agent_approval (tenant_id, status);
