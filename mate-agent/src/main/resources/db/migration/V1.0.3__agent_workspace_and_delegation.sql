CREATE TABLE IF NOT EXISTS mate_agent_workspace (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    task_id VARCHAR(64) NOT NULL,
    repo_path VARCHAR(512) DEFAULT NULL,
    worktree_path VARCHAR(512) DEFAULT NULL,
    branch_name VARCHAR(128) NOT NULL,
    base_ref VARCHAR(128) NOT NULL DEFAULT 'HEAD',
    status VARCHAR(24) NOT NULL DEFAULT 'PROVISIONING',
    handoff_status VARCHAR(24) NOT NULL DEFAULT 'AGENT_CONTROL',
    handoff_owner_id VARCHAR(64) DEFAULT NULL,
    handoff_note VARCHAR(512) DEFAULT NULL,
    preview_url VARCHAR(512) DEFAULT NULL,
    last_diff_stat VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_mate_agent_workspace_task UNIQUE (task_id)
);

CREATE INDEX idx_mate_agent_workspace_tenant ON mate_agent_workspace (tenant_id, status);

CREATE TABLE IF NOT EXISTS mate_agent_delegation (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT NULL,
    task_id VARCHAR(64) NOT NULL,
    team_agent_id VARCHAR(64) DEFAULT NULL,
    member_agent_id VARCHAR(64) DEFAULT NULL,
    member_code VARCHAR(64) NOT NULL,
    member_name VARCHAR(128) DEFAULT NULL,
    member_thread_id VARCHAR(160) NOT NULL,
    workspace_id VARCHAR(64) DEFAULT NULL,
    acp_backend VARCHAR(24) NOT NULL DEFAULT 'BUILTIN',
    prompt TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    result_summary TEXT,
    artifact_json LONGTEXT,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    token_cost INT NOT NULL DEFAULT 0,
    error_message VARCHAR(512) DEFAULT NULL,
    started_at TIMESTAMP DEFAULT NULL,
    finished_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_delegation_task ON mate_agent_delegation (task_id, created_at);
CREATE INDEX idx_mate_agent_delegation_thread ON mate_agent_delegation (member_thread_id);
