-- Read-only DLP-safe share links for MateCloud Agent sessions
CREATE TABLE IF NOT EXISTS mate_agent_task_share (
    id           VARCHAR(64)  NOT NULL PRIMARY KEY,
    tenant_id    VARCHAR(64)  NOT NULL DEFAULT '0',
    task_id      VARCHAR(64)  NOT NULL,
    share_token  VARCHAR(64)  NOT NULL,
    title        VARCHAR(255) NOT NULL,
    created_by   VARCHAR(64)  NULL,
    expires_at   DATETIME     NULL,
    revoked      TINYINT      NOT NULL DEFAULT 0,
    view_count   BIGINT       NOT NULL DEFAULT 0,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_share_token (share_token),
    KEY idx_share_tenant_task (tenant_id, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
