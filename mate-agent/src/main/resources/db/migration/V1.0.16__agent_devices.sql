CREATE TABLE IF NOT EXISTS mate_agent_device (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    device_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(128) NOT NULL,
    platform VARCHAR(32) NOT NULL DEFAULT 'HEADLESS',
    resolution VARCHAR(32) DEFAULT '1920x1080',
    status VARCHAR(32) NOT NULL DEFAULT 'ONLINE',
    leased_by_task_id VARCHAR(64) DEFAULT NULL,
    lease_expires_at TIMESTAMP DEFAULT NULL,
    last_heartbeat_at TIMESTAMP DEFAULT NULL,
    last_screenshot_ref VARCHAR(512) DEFAULT NULL,
    capabilities_json TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_device_tenant ON mate_agent_device (tenant_id, device_code);
