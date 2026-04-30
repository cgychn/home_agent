package com.homeagent.backend.repository;

import com.homeagent.backend.model.ChatMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

@Repository
public class ChatMessageRepository {

    private final JdbcTemplate jdbcTemplate;

    public ChatMessageRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(String conversationId, String role, String content) {
        jdbcTemplate.update(
                "insert into chat_message(conversation_id, role, content) values (?, ?, ?)",
                conversationId, role, content);
    }

    public int countByConversationId(String conversationId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(1) from chat_message where conversation_id = ?",
                Integer.class,
                conversationId);
        return count == null ? 0 : count.intValue();
    }

    public void deleteByConversationId(String conversationId) {
        jdbcTemplate.update("delete from chat_message where conversation_id = ?", conversationId);
    }

    public void deleteAfterId(String conversationId, Long messageId) {
        jdbcTemplate.update(
                "delete from chat_message where conversation_id = ? and id > ?",
                conversationId,
                messageId);
    }

    public List<ChatMessage> findByConversationId(String conversationId) {
        return jdbcTemplate.query(
                "select id, conversation_id, role, content, created_at from chat_message where conversation_id = ? order by id",
                new ChatMessageRowMapper(),
                conversationId);
    }

    public List<ChatMessage> findRecentByConversationId(String conversationId, int limit) {
        List<ChatMessage> messages = jdbcTemplate.query(
                "select id, conversation_id, role, content, created_at from chat_message where conversation_id = ? order by id desc limit ?",
                new ChatMessageRowMapper(),
                conversationId,
                limit);
        Collections.reverse(messages);
        return messages;
    }

    public ChatMessage findLastByRole(String conversationId, String role) {
        List<ChatMessage> messages = jdbcTemplate.query(
                "select id, conversation_id, role, content, created_at from chat_message where conversation_id = ? and role = ? order by id desc limit 1",
                new ChatMessageRowMapper(),
                conversationId,
                role);
        return messages.isEmpty() ? null : messages.get(0);
    }

    private static class ChatMessageRowMapper implements RowMapper<ChatMessage> {
        @Override
        public ChatMessage mapRow(ResultSet rs, int rowNum) throws SQLException {
            ChatMessage message = new ChatMessage();
            message.setId(rs.getLong("id"));
            message.setConversationId(rs.getString("conversation_id"));
            message.setRole(rs.getString("role"));
            message.setContent(rs.getString("content"));
            message.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
            return message;
        }
    }
}
