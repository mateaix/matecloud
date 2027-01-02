-- =============================================================================
-- V1.0.31 — mate-agent ReBAC Outbox 同步补偿表 (RFC-065 §4.1, ANSI/H2 & MySQL 兼容)
-- =============================================================================

CREATE TABLE IF NOT EXISTS mate_authz_outbox (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(32) NOT NULL DEFAULT '1',
    biz_key VARCHAR(128) NOT NULL,
    payload_json TEXT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMP DEFAULT NULL,
    last_error VARCHAR(512) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uk_authz_outbox_biz ON mate_authz_outbox (tenant_id, biz_key);
CREATE INDEX idx_authz_outbox_status ON mate_authz_outbox (status, next_retry_at);
