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
