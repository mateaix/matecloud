CREATE TABLE IF NOT EXISTS mate_agent_schedule (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    name VARCHAR(128) NOT NULL,
    agent_code VARCHAR(64) NOT NULL,
    cron_expression VARCHAR(64) NOT NULL,
    prompt TEXT,
    delivery_channel VARCHAR(16) NOT NULL DEFAULT 'SSE',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    last_run_at TIMESTAMP DEFAULT NULL,
    next_run_at TIMESTAMP DEFAULT NULL,
    last_task_id VARCHAR(64) DEFAULT NULL,
    last_run_status VARCHAR(32) DEFAULT NULL,
    run_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_schedule_tenant ON mate_agent_schedule (tenant_id, status);
CREATE INDEX idx_mate_agent_schedule_next ON mate_agent_schedule (status, next_run_at);

INSERT INTO mate_agent_schedule (id, tenant_id, name, agent_code, cron_expression, prompt, delivery_channel, status, run_count)
VALUES ('sched-daily-ops', '0', '每日平台健康巡检', 'ops-sre', '0 9 * * *',
        '巡检当前平台服务状态、错误率与最近错误日志并输出日报摘要。', 'SSE', 'PAUSED', 0);
