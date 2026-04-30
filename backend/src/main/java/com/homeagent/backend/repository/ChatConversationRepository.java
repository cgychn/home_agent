package com.homeagent.backend.repository;

import com.homeagent.backend.model.ChatConversation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Repository
public class ChatConversationRepository {

    private final JdbcTemplate jdbcTemplate;

    public ChatConversationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(ChatConversation conversation) {
        jdbcTemplate.update(
                "insert into chat_conversation(id, title, last_message, topic_summary) values (?, ?, ?, ?)",
                conversation.getId(), conversation.getTitle(), conversation.getLastMessage(), conversation.getTopicSummary());
    }

    public void updateTitle(String id, String title) {
        jdbcTemplate.update("update chat_conversation set title = ? where id = ?", title, id);
    }

    public void touch(String id, String lastMessage) {
        jdbcTemplate.update(
                "update chat_conversation set last_message = ?, updated_at = current_timestamp where id = ?",
                lastMessage, id);
    }

    public void updateTopicSummary(String id, String topicSummary) {
        jdbcTemplate.update("update chat_conversation set topic_summary = ? where id = ?", topicSummary, id);
    }

    public ChatConversation findById(String id) {
        List<ChatConversation> conversations = jdbcTemplate.query(
                "select id, title, last_message, topic_summary, created_at, updated_at from chat_conversation where id = ?",
                new ChatConversationRowMapper(),
                id);
        return conversations.isEmpty() ? null : conversations.get(0);
    }

    public void deleteById(String id) {
        jdbcTemplate.update("delete from chat_conversation where id = ?", id);
    }

    public List<ChatConversation> findAll() {
        return jdbcTemplate.query(
                "select id, title, last_message, topic_summary, created_at, updated_at from chat_conversation order by updated_at desc, created_at desc",
                new ChatConversationRowMapper());
    }

    public List<ChatConversation> findPage(int offset, int limit) {
        return jdbcTemplate.query(
                "select id, title, last_message, topic_summary, created_at, updated_at from chat_conversation "
                        + "order by updated_at desc, created_at desc limit ? offset ?",
                new ChatConversationRowMapper(),
                limit,
                offset);
    }

    private static class ChatConversationRowMapper implements RowMapper<ChatConversation> {
        @Override
        public ChatConversation mapRow(ResultSet rs, int rowNum) throws SQLException {
            ChatConversation conversation = new ChatConversation();
            conversation.setId(rs.getString("id"));
            conversation.setTitle(rs.getString("title"));
            conversation.setLastMessage(rs.getString("last_message"));
            conversation.setTopicSummary(rs.getString("topic_summary"));
            conversation.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
            conversation.setUpdatedAt(rs.getTimestamp("updated_at").toLocalDateTime());
            return conversation;
        }
    }
}
