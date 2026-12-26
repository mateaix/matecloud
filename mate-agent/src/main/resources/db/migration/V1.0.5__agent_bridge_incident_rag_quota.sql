CREATE TABLE IF NOT EXISTS mate_agent_runner_node (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    node_code VARCHAR(64) NOT NULL,
    display_name VARCHAR(128) DEFAULT NULL,
    capabilities_json TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'OFFLINE',
    remote_address VARCHAR(128) DEFAULT NULL,
    active_tasks INT NOT NULL DEFAULT 0,
    last_heartbeat_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_mate_agent_runner_code UNIQUE (node_code)
);

CREATE TABLE IF NOT EXISTS mate_agent_incident (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    fingerprint VARCHAR(128) NOT NULL,
    alert_name VARCHAR(128) NOT NULL,
    severity VARCHAR(24) NOT NULL DEFAULT 'warning',
    service_name VARCHAR(128) NOT NULL,
    summary TEXT,
    labels_json TEXT,
    status VARCHAR(24) NOT NULL DEFAULT 'DIAGNOSING',
    diagnosis_task_id VARCHAR(64) DEFAULT NULL,
    handoff_task_id VARCHAR(64) DEFAULT NULL,
    root_cause_summary TEXT,
    fired_at TIMESTAMP DEFAULT NULL,
    resolved_at TIMESTAMP DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_incident_fp ON mate_agent_incident (tenant_id, fingerprint);
CREATE INDEX idx_mate_agent_incident_status ON mate_agent_incident (tenant_id, status);

CREATE TABLE IF NOT EXISTS mate_agent_knowledge (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    title VARCHAR(256) NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'runbook',
    tags VARCHAR(256) DEFAULT NULL,
    content TEXT,
    source_ref VARCHAR(256) DEFAULT NULL,
    enabled INT NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_knowledge_tenant ON mate_agent_knowledge (tenant_id, category);

CREATE TABLE IF NOT EXISTS mate_agent_tenant_quota (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) NOT NULL,
    daily_token_limit BIGINT NOT NULL DEFAULT 500000,
    monthly_token_limit BIGINT NOT NULL DEFAULT 10000000,
    max_concurrent_tasks INT NOT NULL DEFAULT 10,
    tokens_used_today BIGINT NOT NULL DEFAULT 0,
    tokens_used_month BIGINT NOT NULL DEFAULT 0,
    tasks_created_today INT NOT NULL DEFAULT 0,
    quota_date VARCHAR(16) DEFAULT NULL,
    quota_month VARCHAR(16) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_mate_agent_quota_tenant UNIQUE (tenant_id)
);

INSERT INTO mate_agent_knowledge (id, tenant_id, title, category, tags, content, source_ref, enabled)
VALUES
  ('kb-runbook-gateway-gray', '0', '网关灰度发布与自动回滚手册', 'runbook', 'gateway,gray,canary,rollback,灰度,回滚,5xx',
   '当 mate-gateway 金丝雀版本出现 5xx 错误率 > 2% 或 P99 > 500ms 时，立即通过 GovernanceRuleStore 将 mate:gateway:gray 中对应服务的规则恢复为变更前快照并广播 mate:gateway:rules:changed 主题。回滚后保留旧稳定实例至少 10 分钟以便排查日志 traceId。',
   'docs/rfcs/gateway-governance.md', 1),
  ('kb-runbook-db-flyway', '0', 'MyBatis-Plus 与 Flyway 迁移故障排查', 'runbook', 'mysql,flyway,mybatis,migration,数据库,迁移',
   '遇到启动时 Flyway 校验失败，检查 V{ver}__{desc}.sql 是否包含非幂等 DDL 或 H2 不兼容语法。MyBatis-Plus 3.5.19 已移除 deleteBatchIds，统一使用 deleteByIds；禁止在业务代码修改已发布的迁移脚本，需新增版本号修正。',
   'AGENTS.md', 1),
  ('kb-runbook-redis-nacos', '0', 'Redis 与 Nacos 连接池抖动应急处置', 'runbook', 'redis,nacos,timeout,pool,连接池,超时',
   '若服务 P99 突然升高且伴随 Redis 命令超时或 Nacos 续约抖动，先通过只读工具 platform_status 与 log_trace_search 采集堆内存与错误堆栈；确认是否为慢查询或热点 Key，必要时经 L2 审批调整 mate-gateway 限流与超时覆盖规则保护核心链路。',
   'docs/nacos-templates/', 1);

INSERT INTO mate_agent_tenant_quota (id, tenant_id, daily_token_limit, monthly_token_limit, max_concurrent_tasks, tokens_used_today, tokens_used_month, tasks_created_today, quota_date, quota_month)
VALUES ('quota-default-0', '0', 500000, 10000000, 10, 0, 0, 0, '2026-12-26', '2026-12');
