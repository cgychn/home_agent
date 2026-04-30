package com.homeagent.backend.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.homeagent.backend.domain.ModelProviderType;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ChatContextSummary;
import com.homeagent.backend.model.ChatMessage;
import com.homeagent.backend.model.ModelProvider;
import com.homeagent.backend.repository.ChatContextSummaryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ChatContextCompressionService {

    private static final String DEFAULT_OLLAMA_BASE_URL = "http://localhost:11434";
    private static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1";
    private static final int RECENT_RAW_MESSAGE_COUNT = 12;
    private static final int FALLBACK_SUMMARY_CHARS = 12000;

    private final Logger logger = LoggerFactory.getLogger(ChatContextCompressionService.class);

    private final ChatContextSummaryRepository summaryRepository;
    private final ContextLengthService contextLengthService;

    public ChatContextCompressionService(ChatContextSummaryRepository summaryRepository,
                                         ContextLengthService contextLengthService) {
        this.summaryRepository = summaryRepository;
        this.contextLengthService = contextLengthService;
    }

    public CompressionResult compressIfNeeded(String conversationId, AiModel model, ModelProvider provider,
                                              List<ChatMessage> history, List<Map<String, String>> currentMessages,
                                              ContextLengthService.ContextLength length) {
        if (history == null || history.isEmpty()) {
            return new CompressionResult(summaryRepository.findLatestByConversationId(conversationId), false);
        }

        ChatContextSummary latest = summaryRepository.findLatestByConversationId(conversationId);
        List<ChatMessage> compressible = compressibleMessages(history, latest);
        if (compressible.isEmpty()) {
            return new CompressionResult(latest, false);
        }

        Long uptoMessageId = compressible.get(compressible.size() - 1).getId();
        String sourceText = renderMessagesForSummary(compressible);
        int sourceTokens = contextLengthService.estimateText(sourceText);
        String previousSummary = latest == null ? null : latest.getSummaryContent();
        String summaryContent;
        try {
            summaryContent = generateSummary(model, provider, previousSummary, sourceText);
        } catch (Exception ex) {
            logger.warn("chat context model compression failed, using fallback summary. conversationId={}", conversationId, ex);
            summaryContent = fallbackSummary(previousSummary, sourceText);
        }
        int summaryTokens = contextLengthService.estimateText(summaryContent);
        summaryRepository.insert(conversationId, uptoMessageId, summaryContent, sourceTokens, summaryTokens);
        ChatContextSummary saved = summaryRepository.findLatestByConversationId(conversationId);
        logger.info("chat context compressed conversationId={} sourceTokens={} summaryTokens={} uptoMessageId={} previousInputTokens={} mode={}",
                conversationId,
                sourceTokens,
                summaryTokens,
                uptoMessageId,
                length == null ? null : length.getInputTokens(),
                length == null ? null : length.getEstimationMode());
        return new CompressionResult(saved, true);
    }

    public List<ChatMessage> recentRawMessages(List<ChatMessage> history, ChatContextSummary summary) {
        List<ChatMessage> afterSummary = new ArrayList<ChatMessage>();
        long upto = summary == null || summary.getUptoMessageId() == null ? 0L : summary.getUptoMessageId().longValue();
        if (history != null) {
            for (ChatMessage message : history) {
                if (message.getId() != null && message.getId().longValue() > upto) {
                    afterSummary.add(message);
                }
            }
        }
        if (afterSummary.size() <= RECENT_RAW_MESSAGE_COUNT) {
            return afterSummary;
        }
        return new ArrayList<ChatMessage>(afterSummary.subList(afterSummary.size() - RECENT_RAW_MESSAGE_COUNT, afterSummary.size()));
    }

    private List<ChatMessage> compressibleMessages(List<ChatMessage> history, ChatContextSummary latest) {
        long summaryUpto = latest == null || latest.getUptoMessageId() == null ? 0L : latest.getUptoMessageId().longValue();
        List<ChatMessage> afterSummary = new ArrayList<ChatMessage>();
        for (ChatMessage message : history) {
            if (message.getId() != null && message.getId().longValue() > summaryUpto) {
                afterSummary.add(message);
            }
        }
        int keepCount = Math.min(RECENT_RAW_MESSAGE_COUNT, afterSummary.size());
        int compressibleCount = afterSummary.size() - keepCount;
        if (compressibleCount <= 0) {
            return new ArrayList<ChatMessage>();
        }
        return new ArrayList<ChatMessage>(afterSummary.subList(0, compressibleCount));
    }

    private String generateSummary(AiModel model, ModelProvider provider, String previousSummary, String sourceText) throws IOException {
        List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
        messages.add(message("system",
                "你是 Home Agent 的上下文压缩器。请用中文输出结构化摘要，只保留后续对话必须知道的信息。"
                        + "必须覆盖：用户目标、已确认事实、服务器/工具结果、未完成事项、约束、重要命令输出结论。"
                        + "不要编造，不要输出寒暄。"));
        StringBuilder user = new StringBuilder();
        if (!isBlank(previousSummary)) {
            user.append("已有历史摘要：\n").append(previousSummary).append("\n\n");
        }
        user.append("需要压缩的新对话片段：\n").append(sourceText);
        messages.add(message("user", user.toString()));

        if (provider.getType() == ModelProviderType.OLLAMA) {
            return completeOllama(model, provider, messages);
        }
        if (provider.getType() == ModelProviderType.OPENAI) {
            return completeOpenAi(model, provider, messages);
        }
        throw new IllegalArgumentException("不支持的模型提供商类型: " + provider.getType());
    }

    private String completeOllama(AiModel model, ModelProvider provider, List<Map<String, String>> messages) throws IOException {
        String url = appendPath(defaultIfBlank(provider.getBaseUrl(), DEFAULT_OLLAMA_BASE_URL), "/api/chat");
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model.getModelKey());
        body.put("stream", false);
        body.put("messages", messages);
        applySummaryParams(body, model.getExtraParams(), provider.getType());

        HttpURLConnection connection = openPostConnection(url, provider.getApiKey());
        writeJson(connection, body);
        ensureSuccess(connection);
        try {
            JSONObject node = JSON.parseObject(readAll(connection));
            JSONObject message = node.getJSONObject("message");
            return message == null ? "" : defaultIfBlank(message.getString("content"), "");
        } finally {
            connection.disconnect();
        }
    }

    private String completeOpenAi(AiModel model, ModelProvider provider, List<Map<String, String>> messages) throws IOException {
        if (isBlank(provider.getApiKey())) {
            throw new IllegalArgumentException("OpenAI 模型提供商未配置 apiKey");
        }
        String url = appendPath(defaultIfBlank(provider.getBaseUrl(), DEFAULT_OPENAI_BASE_URL), "/chat/completions");
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", model.getModelKey());
        body.put("stream", false);
        body.put("messages", messages);
        applySummaryParams(body, model.getExtraParams(), provider.getType());

        HttpURLConnection connection = openPostConnection(url, provider.getApiKey());
        writeJson(connection, body);
        ensureSuccess(connection);
        try {
            JSONObject node = JSON.parseObject(readAll(connection));
            JSONArray choices = node.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                return "";
            }
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            return message == null ? "" : defaultIfBlank(message.getString("content"), "");
        } finally {
            connection.disconnect();
        }
    }

    private String fallbackSummary(String previousSummary, String sourceText) {
        StringBuilder summary = new StringBuilder();
        summary.append("【历史摘要】\n");
        if (!isBlank(previousSummary)) {
            summary.append(previousSummary).append("\n\n");
        }
        summary.append("【未能完成模型压缩时保留的关键历史片段】\n");
        String normalized = defaultIfBlank(sourceText, "").trim();
        if (normalized.length() > FALLBACK_SUMMARY_CHARS) {
            normalized = normalized.substring(normalized.length() - FALLBACK_SUMMARY_CHARS);
        }
        summary.append(normalized);
        return summary.toString();
    }

    private String renderMessagesForSummary(List<ChatMessage> messages) {
        StringBuilder builder = new StringBuilder();
        for (ChatMessage message : messages) {
            if (!"user".equals(message.getRole()) && !"assistant".equals(message.getRole())) {
                continue;
            }
            builder.append("\n--- messageId=").append(message.getId())
                    .append(", role=").append(message.getRole()).append(" ---\n")
                    .append(defaultIfBlank(message.getContent(), ""));
        }
        return builder.toString();
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> message = new LinkedHashMap<String, String>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private void applySummaryParams(Map<String, Object> body, Map<String, Object> extraParams, ModelProviderType providerType) {
        if (extraParams != null) {
            Object temperature = extraParams.get("temperature");
            if (temperature != null) {
                body.put("temperature", temperature);
            }
        }
        if (providerType == ModelProviderType.OLLAMA) {
            Map<String, Object> options = new LinkedHashMap<String, Object>();
            options.put("num_predict", 1200);
            body.put("options", options);
        } else {
            body.put("max_tokens", 1200);
        }
    }

    private HttpURLConnection openPostConnection(String url, String apiKey) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(0);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json");
        if (!isBlank(apiKey)) {
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
        }
        return connection;
    }

    private void writeJson(HttpURLConnection connection, Object body) throws IOException {
        OutputStream outputStream = connection.getOutputStream();
        Writer writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8);
        try {
            writer.write(JSON.toJSONString(body));
        } finally {
            writer.close();
        }
    }

    private void ensureSuccess(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("模型摘要接口调用失败，HTTP " + status + ": " + readError(connection));
        }
    }

    private String readAll(HttpURLConnection connection) throws IOException {
        BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
        try {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
            return body.toString();
        } finally {
            reader.close();
        }
    }

    private String readError(HttpURLConnection connection) throws IOException {
        if (connection.getErrorStream() == null) {
            return "";
        }
        BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(connection.getErrorStream(), StandardCharsets.UTF_8));
        try {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
            return body.toString();
        } finally {
            reader.close();
        }
    }

    private String appendPath(String baseUrl, String path) {
        String normalizedBaseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalizedBaseUrl + path;
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static class CompressionResult {
        private final ChatContextSummary summary;
        private final boolean compressed;

        public CompressionResult(ChatContextSummary summary, boolean compressed) {
            this.summary = summary;
            this.compressed = compressed;
        }

        public ChatContextSummary getSummary() {
            return summary;
        }

        public boolean isCompressed() {
            return compressed;
        }
    }
}
