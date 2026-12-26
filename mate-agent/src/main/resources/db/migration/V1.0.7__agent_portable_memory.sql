CREATE TABLE IF NOT EXISTS mate_agent_memory (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    agent_code VARCHAR(64) NOT NULL DEFAULT '*',
    workspace_id VARCHAR(64) DEFAULT NULL,
    tier VARCHAR(16) NOT NULL DEFAULT 'SEMANTIC',
    title VARCHAR(256) NOT NULL,
    content TEXT,
    tags VARCHAR(256) DEFAULT NULL,
    importance INT NOT NULL DEFAULT 5,
    recall_count INT NOT NULL DEFAULT 0,
    last_recalled_at TIMESTAMP DEFAULT NULL,
    pinned INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_memory_tenant_agent ON mate_agent_memory (tenant_id, agent_code, tier);

INSERT INTO mate_agent_memory (id, tenant_id, agent_code, tier, title, content, tags, importance, recall_count, pinned)
VALUES
  ('mem-sre-rollback', '0', 'ops-sre', 'PROCEDURAL', '灰度异常先回滚后排查',
   '当线上错误率突破 SLO 阈值时，优先恢复变更前 mate-gateway 灰度快照止血，再采集 traceId 与堆快照定位根因。',
   'sre,rollback,gray,灰度,回滚', 9, 0, 1),
  ('mem-coder-ddd', '0', 'coder-ddd', 'PROCEDURAL', 'Domain 层保持零框架依赖',
   'mate-agent domain/ 包严禁引入 Spring/MyBatis/Jakarta/Jackson/Sa-Token；跨层转换统一走 MapStruct。',
   'ddd,domain,mapstruct,架构', 9, 0, 1);
