CREATE TABLE IF NOT EXISTS mate_agent_im_message (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    channel VARCHAR(32) NOT NULL,
    external_msg_id VARCHAR(128) NOT NULL,
    sender_id VARCHAR(128) DEFAULT NULL,
    sender_name VARCHAR(128) DEFAULT NULL,
    chat_id VARCHAR(128) DEFAULT NULL,
    raw_text TEXT NOT NULL,
    routed_agent_code VARCHAR(64) NOT NULL,
    linked_task_id VARCHAR(64) DEFAULT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'RECEIVED',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_im_msg_dedup ON mate_agent_im_message (channel, external_msg_id);
CREATE INDEX idx_mate_agent_im_msg_tenant ON mate_agent_im_message (tenant_id, created_at);
