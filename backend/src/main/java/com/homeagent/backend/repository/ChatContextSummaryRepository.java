package com.homeagent.backend.repository;

import com.homeagent.backend.model.ChatContextSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Repository
public class ChatContextSummaryRepository {

    private final JdbcTemplate jdbcTemplate;

    public ChatContextSummaryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insert(String conversationId, Long uptoMessageId, String summaryContent,
                       int sourceEstimatedTokens, int summaryEstimatedTokens) {
        jdbcTemplate.update(
                "insert into chat_context_summary(conversation_id, upto_message_id, summary_content, source_estimated_tokens, summary_estimated_tokens) values (?, ?, ?, ?, ?)",
                conversationId,
                uptoMessageId,
                summaryContent,
                sourceEstimatedTokens,
                summaryEstimatedTokens);
    }

    public ChatContextSummary findLatestByConversationId(String conversationId) {
        List<ChatContextSummary> summaries = jdbcTemplate.query(
                "select id, conversation_id, upto_message_id, summary_content, source_estimated_tokens, summary_estimated_tokens, created_at " +
                        "from chat_context_summary where conversation_id = ? order by upto_message_id desc, id desc limit 1",
                new ChatContextSummaryRowMapper(),
                conversationId);
        return summaries.isEmpty() ? null : summaries.get(0);
    }

    public void deleteByConversationId(String conversationId) {
        jdbcTemplate.update("delete from chat_context_summary where conversation_id = ?", conversationId);
    }

    public void deleteAfterMessageId(String conversationId, Long messageId) {
        jdbcTemplate.update(
                "delete from chat_context_summary where conversation_id = ? and upto_message_id > ?",
                conversationId,
                messageId);
    }

    private static class ChatContextSummaryRowMapper implements RowMapper<ChatContextSummary> {
        @Override
        public ChatContextSummary mapRow(ResultSet rs, int rowNum) throws SQLException {
            ChatContextSummary summary = new ChatContextSummary();
            summary.setId(rs.getLong("id"));
            summary.setConversationId(rs.getString("conversation_id"));
            summary.setUptoMessageId(rs.getLong("upto_message_id"));
            summary.setSummaryContent(rs.getString("summary_content"));
            summary.setSourceEstimatedTokens(rs.getInt("source_estimated_tokens"));
            summary.setSummaryEstimatedTokens(rs.getInt("summary_estimated_tokens"));
            summary.setCreatedAt(rs.getTimestamp("created_at").toLocalDateTime());
            return summary;
        }
    }
}
