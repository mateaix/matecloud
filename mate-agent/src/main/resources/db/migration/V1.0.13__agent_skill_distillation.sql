CREATE TABLE IF NOT EXISTS mate_agent_distillation (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    source_task_id VARCHAR(64) NOT NULL,
    agent_code VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'CANDIDATE',
    proposed_skill_code VARCHAR(64) NOT NULL,
    proposed_title VARCHAR(128) NOT NULL,
    extracted_pattern TEXT NOT NULL,
    confidence INT NOT NULL DEFAULT 70,
    promoted_skill_id VARCHAR(64) DEFAULT NULL,
    promoted_memory_id VARCHAR(64) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_distill_tenant ON mate_agent_distillation (tenant_id, status);
