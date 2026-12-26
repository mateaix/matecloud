CREATE TABLE IF NOT EXISTS mate_agent_theme (
    id VARCHAR(64) NOT NULL,
    tenant_id VARCHAR(64) DEFAULT '0',
    theme_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    mode VARCHAR(16) NOT NULL DEFAULT 'LIGHT',
    tokens_json TEXT NOT NULL,
    active INT NOT NULL DEFAULT 0,
    builtin INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

CREATE INDEX idx_mate_agent_theme_tenant ON mate_agent_theme (tenant_id, theme_code);

INSERT INTO mate_agent_theme (id, tenant_id, theme_code, name, mode, tokens_json, active, builtin)
VALUES
('theme-seed-light', '0', 'mate-light', 'Mate 简约浅色', 'LIGHT', '{"--bg":"#f8fafc","--surface":"#ffffff","--text":"#0f172a","--primary":"#2563eb"}', 1, 1),
('theme-seed-midnight', '0', 'octop-midnight', 'Octop 午夜深色', 'DARK', '{"--bg":"#0b1120","--surface":"#111827","--text":"#e2e8f0","--primary":"#38bdf8"}', 0, 1);
