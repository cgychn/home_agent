USE home_agent;

ALTER TABLE server_info
  ADD COLUMN agent_service_auth_token VARCHAR(1000) NULL AFTER auth_type;
