USE home_agent;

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
