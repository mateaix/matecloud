CREATE TABLE IF NOT EXISTS mate_agent_llm_provider (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    provider_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(128) NOT NULL,
    protocol VARCHAR(32) NOT NULL DEFAULT 'OPENAI_COMPAT',
    purpose VARCHAR(32) NOT NULL DEFAULT 'CHAT',
    base_url VARCHAR(512) NOT NULL,
    encrypted_api_key TEXT,
    models_json TEXT,
    default_model VARCHAR(128) DEFAULT NULL,
    is_active INT NOT NULL DEFAULT 0,
    enabled INT NOT NULL DEFAULT 1,
    last_test_status VARCHAR(32) DEFAULT 'UNTESTED',
    last_test_message VARCHAR(512) DEFAULT NULL,
    last_test_latency_ms BIGINT DEFAULT 0,
    note VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_llm_tenant_code ON mate_agent_llm_provider (tenant_id, provider_code);
CREATE INDEX idx_mate_agent_llm_active ON mate_agent_llm_provider (tenant_id, purpose, is_active);
