USE home_agent;

ALTER TABLE model_provider
  ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'OLLAMA' AFTER name;

ALTER TABLE model_provider
  ADD KEY idx_model_provider_type (type);
