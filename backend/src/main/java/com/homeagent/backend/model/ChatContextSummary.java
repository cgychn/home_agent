package com.homeagent.backend.model;

import java.time.LocalDateTime;

public class ChatContextSummary {

    private Long id;
    private String conversationId;
    private Long uptoMessageId;
    private String summaryContent;
    private Integer sourceEstimatedTokens;
    private Integer summaryEstimatedTokens;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public Long getUptoMessageId() {
        return uptoMessageId;
    }

    public void setUptoMessageId(Long uptoMessageId) {
        this.uptoMessageId = uptoMessageId;
    }

    public String getSummaryContent() {
        return summaryContent;
    }

    public void setSummaryContent(String summaryContent) {
        this.summaryContent = summaryContent;
    }

    public Integer getSourceEstimatedTokens() {
        return sourceEstimatedTokens;
    }

    public void setSourceEstimatedTokens(Integer sourceEstimatedTokens) {
        this.sourceEstimatedTokens = sourceEstimatedTokens;
    }

    public Integer getSummaryEstimatedTokens() {
        return summaryEstimatedTokens;
    }

    public void setSummaryEstimatedTokens(Integer summaryEstimatedTokens) {
        this.summaryEstimatedTokens = summaryEstimatedTokens;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
