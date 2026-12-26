CREATE TABLE IF NOT EXISTS mate_agent_plugin (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    plugin_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    version VARCHAR(32) NOT NULL DEFAULT '1.0.0',
    author VARCHAR(64) DEFAULT 'matecloud',
    description VARCHAR(512) DEFAULT NULL,
    entry_point VARCHAR(256) DEFAULT NULL,
    permissions_json TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'INSTALLED',
    builtin INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_plugin_tenant ON mate_agent_plugin (tenant_id, plugin_code);

INSERT INTO mate_agent_plugin (id, tenant_id, plugin_code, name, version, author, description, entry_point, permissions_json, status, builtin)
VALUES
('plugin-seed-git', '0', 'plugin-git-inspector', 'Git 变更审计插件', '1.0.0', 'matecloud', '只读分析分支差异与风险文件分布', 'builtin://git-inspector', '["workspace:read","git:diff"]', 'ENABLED', 1),
('plugin-seed-k8s', '0', 'plugin-k8s-readonly', 'K8s 只读巡检插件', '1.0.0', 'matecloud', '查询 Pod/Deployment 状态与最近事件', 'builtin://k8s-readonly', '["metrics:read","knowledge:read"]', 'ENABLED', 1),
('plugin-seed-sql', '0', 'plugin-sql-auditor', 'SQL 安全审计插件', '1.0.0', 'matecloud', '静态检测危险 DML/全表扫描与注入模式', 'builtin://sql-auditor', '["knowledge:read","audit:write"]', 'INSTALLED', 1);
