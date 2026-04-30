USE home_agent;

ALTER TABLE mcp_server_config
  ADD COLUMN visible TINYINT(1) NOT NULL DEFAULT 1 AFTER enabled,
  ADD COLUMN source_type VARCHAR(50) NULL AFTER visible,
  ADD COLUMN source_server_id BIGINT NULL AFTER source_type,
  ADD COLUMN last_sync_status VARCHAR(30) NULL AFTER source_server_id,
  ADD COLUMN last_sync_error VARCHAR(1000) NULL AFTER last_sync_status,
  ADD KEY idx_mcp_server_config_visible (visible),
  ADD KEY idx_mcp_server_config_source (source_type, source_server_id);
