CREATE TABLE IF NOT EXISTS mate_agent_managed_pool (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    pool_code VARCHAR(64) NOT NULL,
    agent_code VARCHAR(64) NOT NULL,
    min_replicas INT NOT NULL DEFAULT 1,
    max_replicas INT NOT NULL DEFAULT 10,
    current_replicas INT NOT NULL DEFAULT 1,
    target_queue_depth INT NOT NULL DEFAULT 3,
    status VARCHAR(32) NOT NULL DEFAULT 'RUNNING',
    health_status VARCHAR(32) NOT NULL DEFAULT 'HEALTHY',
    last_scaled_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_pool_tenant ON mate_agent_managed_pool (tenant_id, pool_code);

INSERT INTO mate_agent_managed_pool (id, tenant_id, pool_code, agent_code, min_replicas, max_replicas, current_replicas, target_queue_depth, status, health_status)
VALUES ('pool-seed-coder', '0', 'pool-dev-coder', 'dev-coder', 1, 8, 2, 3, 'RUNNING', 'HEALTHY');
