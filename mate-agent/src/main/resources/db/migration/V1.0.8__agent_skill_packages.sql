CREATE TABLE IF NOT EXISTS mate_agent_skill (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    version VARCHAR(32) NOT NULL DEFAULT '1.0.0',
    category VARCHAR(64) NOT NULL DEFAULT 'engineering',
    description VARCHAR(512) DEFAULT NULL,
    prompt_template TEXT,
    tool_bindings_json TEXT,
    share_scope VARCHAR(16) NOT NULL DEFAULT 'TENANT',
    install_count INT NOT NULL DEFAULT 0,
    enabled INT NOT NULL DEFAULT 1,
    built_in INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_mate_agent_skill_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS mate_agent_skill_binding (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    agent_code VARCHAR(64) NOT NULL,
    skill_code VARCHAR(64) NOT NULL,
    enabled INT NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_skill_binding_agent ON mate_agent_skill_binding (tenant_id, agent_code);

INSERT INTO mate_agent_skill (id, tenant_id, code, name, version, category, description, prompt_template, tool_bindings_json, share_scope, install_count, enabled, built_in)
VALUES
  ('skill-ddd-arch-review', '0', 'ddd-arch-review', 'DDD 四层架构审查', '1.0.0', 'architecture',
   '自动核验 domain 层零框架依赖、CQRS 分离、MapStruct 转换与聚合根不变量。',
   '请按 DDD 4 层规范审查目标模块：检查 domain 无框架注解、写/读分离与错误码规范。',
   '["workspace_list_files","workspace_read_file","workspace_git_diff"]', 'GLOBAL', 12, 1, 1),
  ('skill-sql-perf-audit', '0', 'sql-perf-audit', 'SQL 与 Flyway 性能审查', '1.0.0', 'database',
   '检查慢查询索引覆盖、幂等 DDL 以及 MySQL/H2 双引擎兼容性。',
   '请检查目标表结构与迁移脚本：评估索引选择性、避免 SELECT * 与破坏性变更。',
   '["db_schema_describe","memory_search"]', 'GLOBAL', 8, 1, 1),
  ('skill-incident-triage', '0', 'incident-triage', '线上告警快速分诊', '1.0.0', 'ops',
   '标准化采集服务状态、5m 指标与最近错误日志并匹配 Runbook。',
   '先采集 platform_status 与 metric_query，再拉取 log_trace_search 并给出止血建议。',
   '["platform_status","metric_query","log_trace_search","memory_search"]', 'GLOBAL', 15, 1, 1),
  ('skill-canary-release-guard', '0', 'canary-release-guard', '金丝雀灰度护航', '1.0.0', 'deploy',
   '发布前强制预检与基线快照，SLO 违约自动回滚。',
   '执行 deploy_preflight_check，确认通过后再申请 L2 gateway_gray_apply 审批。',
   '["deploy_preflight_check","gateway_gray_preview","gateway_gray_apply"]', 'GLOBAL', 10, 1, 1);
