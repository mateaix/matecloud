CREATE TABLE IF NOT EXISTS mate_agent_bridge_peer (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    peer_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(128) NOT NULL,
    endpoint_url VARCHAR(512) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    encrypted_token TEXT,
    remote_agents_json TEXT,
    last_probe_at TIMESTAMP DEFAULT NULL,
    last_error VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_bridge_peer_tenant ON mate_agent_bridge_peer (tenant_id, peer_code);
