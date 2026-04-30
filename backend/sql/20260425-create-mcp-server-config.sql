USE home_agent;

CREATE TABLE IF NOT EXISTS mcp_server_config (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  code VARCHAR(100) NOT NULL,
  transport_type VARCHAR(30) NOT NULL,
  endpoint_url VARCHAR(1000) NULL,
  command VARCHAR(1000) NULL,
  args JSON NULL,
  env JSON NULL,
  headers JSON NULL,
  tools JSON NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 0,
  visible TINYINT(1) NOT NULL DEFAULT 1,
  source_type VARCHAR(50) NULL,
  source_server_id BIGINT NULL,
  last_sync_status VARCHAR(30) NULL,
  last_sync_error VARCHAR(1000) NULL,
  remark VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_mcp_server_config_code (code),
  KEY idx_mcp_server_config_enabled (enabled),
  KEY idx_mcp_server_config_visible (visible),
  KEY idx_mcp_server_config_source (source_type, source_server_id),
  KEY idx_mcp_server_config_transport_type (transport_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
