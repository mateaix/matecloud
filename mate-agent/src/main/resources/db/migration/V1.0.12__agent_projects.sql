CREATE TABLE IF NOT EXISTS mate_agent_project (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    project_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    description VARCHAR(512) DEFAULT NULL,
    repo_url VARCHAR(512) DEFAULT NULL,
    default_branch VARCHAR(64) NOT NULL DEFAULT 'main',
    default_agent_code VARCHAR(64) DEFAULT 'dev-delivery-team',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    owner_id VARCHAR(64) DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_project_tenant ON mate_agent_project (tenant_id, project_code);

CREATE TABLE IF NOT EXISTS mate_agent_project_member (
    id VARCHAR(64) NOT NULL,
    project_id VARCHAR(64) NOT NULL,
    member_type VARCHAR(16) NOT NULL DEFAULT 'USER',
    member_ref VARCHAR(128) NOT NULL,
    role VARCHAR(32) NOT NULL DEFAULT 'VIEWER',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_proj_member_pid ON mate_agent_project_member (project_id, member_type, member_ref);

INSERT INTO mate_agent_project (id, tenant_id, project_code, name, description, repo_url, default_branch, default_agent_code, status, owner_id)
VALUES ('proj-matecloud-seed', '0', 'proj-matecloud', 'MateCloud 核心平台', '默认研发与运维协作项目空间', 'https://github.com/mateaix/matecloud', 'dev', 'dev-delivery-team', 'ACTIVE', 'system');

INSERT INTO mate_agent_project_member (id, project_id, member_type, member_ref, role)
VALUES ('proj-mem-seed-1', 'proj-matecloud-seed', 'USER', 'system', 'OWNER'),
       ('proj-mem-seed-2', 'proj-matecloud-seed', 'AGENT', 'dev-delivery-team', 'MAINTAINER');
