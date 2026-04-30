USE home_agent;

ALTER TABLE chat_conversation
  ADD COLUMN topic_summary VARCHAR(500) NULL AFTER last_message;
