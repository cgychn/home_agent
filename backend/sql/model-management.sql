CREATE DATABASE IF NOT EXISTS home_agent
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE home_agent;

CREATE TABLE IF NOT EXISTS server_info (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  host VARCHAR(255) NOT NULL,
  ssh_port INT NOT NULL,
  ssh_user VARCHAR(100) NOT NULL,
  auth_type VARCHAR(50) NOT NULL,
  agent_service_auth_token VARCHAR(1000) NULL,
  tags JSON NULL,
  remark VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_server_info_host (host),
  KEY idx_server_info_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS model_provider (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  type VARCHAR(20) NOT NULL,
  code VARCHAR(100) NULL,
  base_url VARCHAR(500) NULL,
  api_key VARCHAR(500) NULL,
  remark VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_model_provider_type (type),
  UNIQUE KEY uk_model_provider_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_model (
  id BIGINT NOT NULL AUTO_INCREMENT,
  provider_id BIGINT NOT NULL,
  name VARCHAR(100) NOT NULL,
  model_key VARCHAR(150) NOT NULL,
  type VARCHAR(20) NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 0,
  extra_params JSON NULL,
  remark VARCHAR(500) NULL,
  active_type VARCHAR(20) GENERATED ALWAYS AS (CASE WHEN enabled = 1 THEN type ELSE NULL END) STORED,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_model_provider_key (provider_id, model_key),
  UNIQUE KEY uk_ai_model_active_type (active_type),
  KEY idx_ai_model_provider_id (provider_id),
  KEY idx_ai_model_type (type),
  CONSTRAINT fk_ai_model_provider
    FOREIGN KEY (provider_id) REFERENCES model_provider (id)
    ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mcp_server_config (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  code VARCHAR(100) NOT NULL,
  transport_type VARCHAR(30) NOT NULL,
  endpoint_url VARCHAR(1000) NULL,
  auth_token VARCHAR(1000) NULL,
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

CREATE TABLE IF NOT EXISTS chat_conversation (
  id VARCHAR(80) NOT NULL,
  title VARCHAR(200) NOT NULL,
  last_message VARCHAR(500) NULL,
  topic_summary VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chat_conversation_updated_at (updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS chat_message (
  id BIGINT NOT NULL AUTO_INCREMENT,
  conversation_id VARCHAR(80) NOT NULL,
  role VARCHAR(20) NOT NULL,
  content MEDIUMTEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chat_message_conversation_id_id (conversation_id, id),
  CONSTRAINT fk_chat_message_conversation
    FOREIGN KEY (conversation_id) REFERENCES chat_conversation (id)
    ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS chat_context_summary (
  id BIGINT NOT NULL AUTO_INCREMENT,
  conversation_id VARCHAR(80) NOT NULL,
  upto_message_id BIGINT NOT NULL,
  summary_content MEDIUMTEXT NOT NULL,
  source_estimated_tokens INT NOT NULL DEFAULT 0,
  summary_estimated_tokens INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chat_context_summary_conversation_upto (conversation_id, upto_message_id),
  CONSTRAINT fk_chat_context_summary_conversation
    FOREIGN KEY (conversation_id) REFERENCES chat_conversation (id)
    ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
