package com.homeagent.backend.service;

import com.homeagent.backend.dto.CreateChatConversationRequest;
import com.homeagent.backend.model.ChatConversation;
import com.homeagent.backend.model.ChatMessage;
import com.homeagent.backend.repository.ChatContextSummaryRepository;
import com.homeagent.backend.repository.ChatConversationRepository;
import com.homeagent.backend.repository.ChatMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ChatConversationService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatContextSummaryRepository contextSummaryRepository;

    public ChatConversationService(ChatConversationRepository conversationRepository, ChatMessageRepository messageRepository,
                                   ChatContextSummaryRepository contextSummaryRepository) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.contextSummaryRepository = contextSummaryRepository;
    }

    public ChatConversation create(CreateChatConversationRequest request) {
        ChatConversation conversation = new ChatConversation();
        conversation.setId(newConversationId());
        conversation.setTitle(defaultIfBlank(request == null ? null : request.getTitle(), "新会话"));
        conversation.setLastMessage("");
        conversationRepository.insert(conversation);
        return conversationRepository.findById(conversation.getId());
    }

    public List<ChatConversation> list() {
        return conversationRepository.findAll();
    }

    public List<ChatConversation> listPage(int offset, int limit) {
        int normalizedOffset = Math.max(0, offset);
        int normalizedLimit = Math.max(1, Math.min(limit, 50));
        return conversationRepository.findPage(normalizedOffset, normalizedLimit);
    }

    public List<ChatMessage> listMessages(String conversationId) {
        ensureExists(conversationId);
        return messageRepository.findByConversationId(conversationId);
    }

    @Transactional
    public void delete(String conversationId) {
        ensureExists(conversationId);
        contextSummaryRepository.deleteByConversationId(conversationId);
        messageRepository.deleteByConversationId(conversationId);
        conversationRepository.deleteById(conversationId);
    }

    public ChatConversation ensureConversation(String conversationId, String firstMessage) {
        if (!isBlank(conversationId)) {
            ChatConversation existing = conversationRepository.findById(conversationId);
            if (existing != null) {
                return existing;
            }
        }
        ChatConversation conversation = new ChatConversation();
        conversation.setId(isBlank(conversationId) ? newConversationId() : conversationId);
        conversation.setTitle(toTitle(firstMessage));
        conversation.setLastMessage("");
        conversationRepository.insert(conversation);
        return conversationRepository.findById(conversation.getId());
    }

    public int countMessages(String conversationId) {
        return messageRepository.countByConversationId(conversationId);
    }

    public void saveMessage(String conversationId, String role, String content) {
        messageRepository.insert(conversationId, role, content);
        conversationRepository.touch(conversationId, preview(content));
    }

    public ChatMessage lastUserMessage(String conversationId) {
        ensureExists(conversationId);
        return messageRepository.findLastByRole(conversationId, "user");
    }

    @Transactional
    public void truncateAfterMessage(String conversationId, Long messageId, String lastMessage) {
        ensureExists(conversationId);
        messageRepository.deleteAfterId(conversationId, messageId);
        contextSummaryRepository.deleteAfterMessageId(conversationId, messageId);
        conversationRepository.touch(conversationId, preview(lastMessage));
    }

    public void maybeUpdateTitle(String conversationId, String message) {
        ChatConversation conversation = conversationRepository.findById(conversationId);
        if (conversation != null && ("新会话".equals(conversation.getTitle()) || isBlank(conversation.getTitle()))) {
            conversationRepository.updateTitle(conversationId, toTitle(message));
        }
    }

    public void maybeUpdateTopicSummaryAfterFirstUserMessage(String conversationId, String message) {
        ChatConversation conversation = conversationRepository.findById(conversationId);
        if (conversation == null || !isBlank(conversation.getTopicSummary())) {
            return;
        }
        if (messageRepository.countByConversationId(conversationId) == 1) {
            conversationRepository.updateTopicSummary(conversationId, toTopicSummary(message));
        }
    }

    public List<ChatMessage> recentMessages(String conversationId, int limit) {
        return messageRepository.findRecentByConversationId(conversationId, limit);
    }

    private void ensureExists(String conversationId) {
        if (isBlank(conversationId) || conversationRepository.findById(conversationId) == null) {
            throw new IllegalArgumentException("会话不存在: " + conversationId);
        }
    }

    private String newConversationId() {
        return "chat-" + UUID.randomUUID().toString();
    }

    private String toTitle(String message) {
        String text = defaultIfBlank(message, "新会话").replaceAll("\\s+", " ").trim();
        return text.length() > 30 ? text.substring(0, 30) : text;
    }

    private String toTopicSummary(String message) {
        String text = defaultIfBlank(message, "未命名主题").replaceAll("\\s+", " ").trim();
        text = text.replaceFirst("^(请|帮我|帮忙|麻烦|能不能|可以|我想|我要|请你|你帮我)(看一下|查一下|检查一下|分析一下|排查一下|处理一下)?", "");
        text = text.replaceFirst("^(一下|下|一下子)", "");
        text = text.trim();
        if (text.isEmpty()) {
            text = defaultIfBlank(message, "未命名主题").replaceAll("\\s+", " ").trim();
        }
        text = text.replaceAll("[。！？!?；;，,]+$", "");
        return text.length() > 56 ? text.substring(0, 56) : text;
    }

    private String preview(String content) {
        String text = defaultIfBlank(content, "").replaceAll("\\s+", " ").trim();
        return text.length() > 120 ? text.substring(0, 120) : text;
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
