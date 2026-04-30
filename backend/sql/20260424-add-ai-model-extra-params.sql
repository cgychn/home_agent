USE home_agent;

ALTER TABLE ai_model
  ADD COLUMN extra_params JSON NULL AFTER enabled;
