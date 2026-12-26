ALTER TABLE mate_agent_profile ADD COLUMN mbti_type VARCHAR(8) DEFAULT NULL;
ALTER TABLE mate_agent_profile ADD COLUMN share_scope VARCHAR(16) NOT NULL DEFAULT 'TENANT';
ALTER TABLE mate_agent_profile ADD COLUMN forked_from_id VARCHAR(64) DEFAULT NULL;
ALTER TABLE mate_agent_profile ADD COLUMN fork_count INT NOT NULL DEFAULT 0;

UPDATE mate_agent_profile SET mbti_type = 'ISTJ', share_scope = 'GLOBAL' WHERE code = 'ops-sre';
UPDATE mate_agent_profile SET mbti_type = 'INTJ', share_scope = 'GLOBAL' WHERE code = 'coder-ddd';
UPDATE mate_agent_profile SET mbti_type = 'ISTP', share_scope = 'GLOBAL' WHERE code = 'tester-qa';
UPDATE mate_agent_profile SET mbti_type = 'ESTJ', share_scope = 'GLOBAL' WHERE code = 'deployer-release';
UPDATE mate_agent_profile SET mbti_type = 'ENTJ', share_scope = 'GLOBAL' WHERE code = 'architect-reviewer';
UPDATE mate_agent_profile SET share_scope = 'GLOBAL' WHERE kind = 'TEAM';
