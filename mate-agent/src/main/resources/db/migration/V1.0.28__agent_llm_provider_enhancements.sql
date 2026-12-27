ALTER TABLE mate_agent_llm_provider ADD COLUMN priority INT NOT NULL DEFAULT 100;
ALTER TABLE mate_agent_llm_provider ADD COLUMN failover_enabled INT NOT NULL DEFAULT 1;
ALTER TABLE mate_agent_llm_provider ADD COLUMN stream_usage INT NOT NULL DEFAULT 1;
