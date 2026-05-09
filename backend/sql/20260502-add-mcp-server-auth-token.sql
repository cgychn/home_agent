USE home_agent;

ALTER TABLE mcp_server_config
  ADD COLUMN auth_token VARCHAR(1000) NULL AFTER endpoint_url;
