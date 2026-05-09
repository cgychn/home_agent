package com.homeagent.backend.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.homeagent.backend.domain.ModelType;
import com.homeagent.backend.domain.ModelProviderType;
import com.homeagent.backend.domain.RiskLevel;
import com.homeagent.backend.dto.ChatRequest;
import com.homeagent.backend.dto.McpConfirmRequest;
import com.homeagent.backend.dto.McpToolCallRequest;
import com.homeagent.backend.model.AiModel;
import com.homeagent.backend.model.ChatContextSummary;
import com.homeagent.backend.model.ChatConversation;
import com.homeagent.backend.model.ChatMessage;
import com.homeagent.backend.model.McpServerConfig;
import com.homeagent.backend.model.ModelProvider;
import com.homeagent.backend.model.ServerInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ChatService {

    private static final Long SSE_TIMEOUT_MS = 0L;
    private static final String DEFAULT_OLLAMA_BASE_URL = "http://localhost:11434";
    private static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1";
    private static final int MAX_MCP_CALL_ROUNDS = 100;
    private static final long MCP_CONFIRM_TIMEOUT_MINUTES = 10L;
    private static final Pattern MCP_CALL_PATTERN = Pattern.compile(
            "^\\s*<MCP_CALL>\\s*(\\{[\\s\\S]*})\\s*</MCP_CALL>\\s*$");
    private static final Pattern SUBTASK_CALL_PATTERN = Pattern.compile(
            "^\\s*<SUBTASK_CALL>\\s*(\\{[\\s\\S]*})\\s*</SUBTASK_CALL>\\s*$");
    private static final Pattern MCP_CALL_HISTORY_PATTERN = Pattern.compile(
            "<MCP_CALL>\\s*(\\{[\\s\\S]*?})\\s*</MCP_CALL>");
    private static final Pattern SUBTASK_CALL_HISTORY_PATTERN = Pattern.compile(
            "<SUBTASK_CALL>\\s*(\\{[\\s\\S]*?})\\s*</SUBTASK_CALL>");
    private static final Pattern MCP_HISTORY_EVENT_PATTERN = Pattern.compile(
            "<MCP_CALL>\\s*(\\{[\\s\\S]*?})\\s*</MCP_CALL>|<SUBTASK_CALL>\\s*(\\{[\\s\\S]*?})\\s*</SUBTASK_CALL>|(?:^|\\R)MCP_RESULT:\\s*([^\\r\\n]*)|(?:^|\\R)MCP_REJECTED:\\s*(\\{[^\\r\\n]*})|(?:^|\\R)SUBTASK_RESULT:\\s*([^\\r\\n]*)");
    private static final Pattern MCP_REJECTED_HISTORY_PATTERN = Pattern.compile(
            "MCP_REJECTED:\\s*(\\{[^\\n]*})");

    private final Logger logger = LoggerFactory.getLogger(ChatService.class);

    private final ModelAdminService modelAdminService;
    private final ChatSkillService chatSkillService;
    private final McpService mcpService;
    private final ChatConversationService chatConversationService;
    private final ServerService serverService;
    private final ContextLengthService contextLengthService;
    private final ChatContextCompressionService chatContextCompressionService;
    private final SystemPromptTemplateService systemPromptTemplateService;
    private final CommandRiskService commandRiskService;
    private final Map<String, PendingMcpConfirmation> pendingMcpConfirmations =
            new ConcurrentHashMap<String, PendingMcpConfirmation>();

    public interface TokenOutCallBack {
        boolean onTokenOut(String token, boolean done) throws IOException;
    }

    public ChatService(ModelAdminService modelAdminService, ChatSkillService chatSkillService, McpService mcpService,
                       ChatConversationService chatConversationService, ServerService serverService,
                       ContextLengthService contextLengthService,
                       ChatContextCompressionService chatContextCompressionService,
                       SystemPromptTemplateService systemPromptTemplateService,
                       CommandRiskService commandRiskService) {
        this.modelAdminService = modelAdminService;
        this.chatSkillService = chatSkillService;
        this.mcpService = mcpService;
        this.chatConversationService = chatConversationService;
        this.serverService = serverService;
        this.contextLengthService = contextLengthService;
        this.chatContextCompressionService = chatContextCompressionService;
        this.systemPromptTemplateService = systemPromptTemplateService;
        this.commandRiskService = commandRiskService;
    }

    public SseEmitter chat(ChatRequest request) {
        AiModel chatModel = modelAdminService.getRequiredActiveModel(ModelType.CHAT);
        ModelProvider provider = modelAdminService.getRequiredProvider(chatModel.getProviderId());
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);

        CompletableFuture.runAsync(() -> streamChat(request, provider, chatModel, emitter, true, null));
        return emitter;
    }

    public SseEmitter regenerateLastAnswer(String conversationId) {
        AiModel chatModel = modelAdminService.getRequiredActiveModel(ModelType.CHAT);
        ModelProvider provider = modelAdminService.getRequiredProvider(chatModel.getProviderId());
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);

        CompletableFuture.runAsync(() -> {
            try {
                ChatMessage lastUserMessage = chatConversationService.lastUserMessage(conversationId);
                if (lastUserMessage == null) {
                    throw new IllegalArgumentException("当前会话没有可重新回答的用户消息");
                }
                ChatRequest request = new ChatRequest();
                request.setConversationId(conversationId);
                request.setMessage(lastUserMessage.getContent());
                request.setDisplayMessage(lastUserMessage.getContent());
                streamChat(request, provider, chatModel, emitter, false, lastUserMessage.getId());
            } catch (Exception ex) {
                completeWithError(emitter, ex);
            }
        });
        return emitter;
    }

    public SseEmitter debugStream() {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        CompletableFuture.runAsync(() -> {
            try {
                String[] tokens = new String[]{"debug", " ", "sse", " ", "stream", "\n"};
                for (String token : tokens) {
                    sendToken(emitter, token);
                    sleepQuietly(500);
                }
                emitter.send(SseEmitter.event()
                        .name("done")
                        .data("[DONE]", MediaType.TEXT_PLAIN));
                emitter.complete();
            } catch (Exception ex) {
                completeWithError(emitter, ex);
            }
        });
        return emitter;
    }

    public void confirmMcpCall(McpConfirmRequest request) {
        PendingMcpConfirmation pending = pendingMcpConfirmations.remove(request.getConfirmationId());
        if (pending == null) {
            throw new IllegalArgumentException("MCP 确认请求不存在或已处理: " + request.getConfirmationId());
        }
        pending.decision.complete(Boolean.valueOf(request.isApproved()));
    }

    public boolean checkMcpStartFormat(String text) {
        if (text.trim().length() >= "<MCP_CALL>".length() && text.trim().startsWith("<MCP_CALL>")) {
            return true;
        }
        return "<MCP_CALL>".startsWith(text.trim());
    }

    public boolean checkSubTaskStartFormat(String text) {
        if (text.trim().length() >= "<SUBTASK_CALL>".length() && text.trim().startsWith("<SUBTASK_CALL>")) {
            return true;
        }
        return "<SUBTASK_CALL>".startsWith(text.trim());
    }

    public boolean checkMcpEndFormat(String text) {
        return text.trim().contains("</MCP_CALL>");
    }

    public boolean checkSubTaskEndFormat(String text) {
        return text.trim().contains("</SUBTASK_CALL>");
    }

    private void streamChat(ChatRequest request, ModelProvider provider, AiModel chatModel, SseEmitter emitter,
                            boolean saveUserMessage, Long truncateAfterMessageId) {
        try {
            String displayMessage = defaultIfBlank(request.getDisplayMessage(), request.getMessage());
            ChatConversation conversation = chatConversationService.ensureConversation(request.getConversationId(), displayMessage);
            request.setConversationId(conversation.getId());
            if (truncateAfterMessageId != null) {
                chatConversationService.truncateAfterMessage(conversation.getId(), truncateAfterMessageId, displayMessage);
            }
            if (saveUserMessage) {
                chatConversationService.maybeUpdateTitle(conversation.getId(), displayMessage);
                chatConversationService.saveMessage(conversation.getId(), "user", displayMessage);
                chatConversationService.maybeUpdateTopicSummaryAfterFirstUserMessage(conversation.getId(), displayMessage);
            }
            StringBuilder assistantContent = new StringBuilder();

            emitter.send(SseEmitter.event()
                    .name("session")
                    .data(JSON.toJSONString(conversation), MediaType.APPLICATION_JSON));
            ChatRuntimeContext runtimeContext = resolveRuntimeContext(request);
            List<ChatSkill> skills = runtimeContext.skills;
            emitter.send(SseEmitter.event()
                    .name("model")
                    .data(JSON.toJSONString(chatModel), MediaType.APPLICATION_JSON));
            emitter.send(SseEmitter.event()
                    .name("skills")
                    .data(JSON.toJSONString(toSkillPayload(skills)), MediaType.APPLICATION_JSON));
            emitter.send(SseEmitter.event()
                    .name("mcp")
                    .data(JSON.toJSONString(toMcpPayload(runtimeContext.mcpServers)), MediaType.APPLICATION_JSON));
            emitter.send(SseEmitter.event()
                    .name("servers")
                    .data(JSON.toJSONString(toServerPayload(runtimeContext.servers)), MediaType.APPLICATION_JSON));

            List<Map<String, String>> extraMessages = new ArrayList<>();
            AtomicBoolean mcpCorrectionUsed = new AtomicBoolean(false);
            for (int round = 0; round <= MAX_MCP_CALL_ROUNDS; round++) {
                StringBuilder roundContent = new StringBuilder();
                AtomicBoolean startMatchMcpCall = new AtomicBoolean(false);
                AtomicBoolean haveToolCall = new AtomicBoolean(false);
                StringBuilder mcpCallContent = new StringBuilder();
                StringBuilder fullContent = new StringBuilder();
                StringBuilder rawOut = new StringBuilder();
                streamModel(request, provider, chatModel, emitter, runtimeContext, extraMessages, roundContent, false, (token, done) -> {
                    rawOut.append(token);
                    fullContent.append(token);
                    if (token.contains("<") && !startMatchMcpCall.get()) {
                        logger.info("mcp matched");
                        startMatchMcpCall.set(true);
                        String left = token.substring(0, token.indexOf("<"));
                        String right = token.substring(token.indexOf("<"));
//                        logger.info("left: " + left + " right: " + right + " token: " + token);
                        if (!left.isEmpty()) {
                            sendToken(emitter, left);
                        }
                        mcpCallContent.append(right);
                        // <开头但有可能不是MCP_CALL
                        if (!checkMcpStartFormat(mcpCallContent.toString()) && !checkSubTaskStartFormat(mcpCallContent.toString())) {
                            logger.info("not mcp call: " + mcpCallContent);
                            sendToken(emitter, mcpCallContent.toString());
                            mcpCallContent.setLength(0);
                            startMatchMcpCall.set(false);
                        }
                    } else {
                        if (!startMatchMcpCall.get()) {
                            sendToken(emitter, token);
                        } else {
                            mcpCallContent.append(token);
                            if (!checkMcpStartFormat(mcpCallContent.toString()) && !checkSubTaskStartFormat(mcpCallContent.toString())) {
                                sendToken(emitter, mcpCallContent.toString());
                                startMatchMcpCall.set(false);
                                mcpCallContent.setLength(0);
                            }
                        }
                    }

                    if (startMatchMcpCall.get() && done) {
                        boolean isMcpCall = false;
                        boolean isSubTaskCall = false;
                        if (!checkMcpEndFormat(mcpCallContent.toString()) && !checkSubTaskEndFormat(mcpCallContent.toString())) {
                            logger.info("not standard mcp call: " + mcpCallContent);
                            // 修复 mcpCallContent，从 mcpCallContent 中构造一个标准的格式
                            // 1. 先匹配出一个最大的json
                            int start = mcpCallContent.indexOf("{");
                            int end = mcpCallContent.lastIndexOf("}");
                            if (start < 0 || end < start) {
                                sendToken(emitter, mcpCallContent.toString());
                                startMatchMcpCall.set(false);
                                mcpCallContent.setLength(0);
                                return true;
                            }
                            // 2. 拼接成标准格式
                            String content;
                            if (mcpCallContent.toString().trim().startsWith("<M")) {
                                content = "<MCP_CALL>" + mcpCallContent.substring(start, end + 1) + "</MCP_CALL>";
                            } else {
                                content = "<SUBTASK_CALL>" + mcpCallContent.substring(start, end + 1) + "</SUBTASK_CALL>";
                            }
                            // 3. 修复重置mcpCallContent、fullContent，防止对后面的会话产生影响
                            mcpCallContent.setLength(0);
                            mcpCallContent.append(content);
                            fullContent.setLength(0);
                            fullContent.append(mcpCallContent);
                            logger.info("fixed mcp call: " + mcpCallContent);
                        }

                        startMatchMcpCall.set(false);
                        // call mcp tool
                        logger.info("stream call mcp: {}", mcpCallContent);

                        if (mcpCallContent.toString().trim().startsWith("<M")) {
                            isMcpCall = true;
                            isSubTaskCall = false;
                        } else {
                            isSubTaskCall = true;
                            isMcpCall = false;
                        };

                        haveToolCall.set(true);
                        if (isMcpCall) {
                            logger.info("do mcp call");
                            McpCall mcpCall;
                            try {
                                mcpCall = parseMcpCall(mcpCallContent.toString());
                                if (mcpCall == null) {
                                    throw new IllegalArgumentException("MCP_CALL 格式不符合要求，必须是 <MCP_CALL>{...}</MCP_CALL>");
                                }
                            } catch (RuntimeException ex) {
                                if (mcpCorrectionUsed.compareAndSet(false, true)) {
                                    logger.info("mcp call parse failed, asking model to correct format: {}", ex.getMessage());
                                    extraMessages.add(message("assistant", mcpCallContent.toString()));
                                    extraMessages.add(message("user", buildMcpCorrectionMessage(mcpCallContent.toString(), ex)));
                                    fullContent.setLength(0);
                                    mcpCallContent.setLength(0);
                                    return true;
                                }
                                throw ex;
                            }
                            if (!canAutoApproveMcpCall(mcpCall)) {
                                PendingMcpConfirmation pending = createPendingMcpConfirmation(mcpCall);
                                emitter.send(SseEmitter.event()
                                        .name("pending_mcp_call")
                                        .data(JSON.toJSONString(toExternalMcpPayload(mcpCall, pending.confirmationId)), MediaType.APPLICATION_JSON));

                                boolean approved = awaitMcpConfirmation(pending);
                                if (!approved) {
                                    emitter.send(SseEmitter.event()
                                            .name("mcp_rejected")
                                            .data(JSON.toJSONString(toExternalMcpPayload(mcpCall, pending.confirmationId)), MediaType.APPLICATION_JSON));
                                    extraMessages.add(message("assistant", roundContent.toString()));
                                    extraMessages.add(message("user", buildMcpRejectedMessage(mcpCall)));
//                                    assistantContent.append("\n\nMCP_REJECTED: ").append(JSON.toJSONString(mcpCall.toPayload())).append("\n\n");
                                    fullContent.append("\n\nMCP_REJECTED: ").append(JSON.toJSONString(mcpCall.toPayload())).append("\n\n");
                                    return true;
                                }
                            }

                            emitter.send(SseEmitter.event()
                                    .name("mcp_call")
                                    .data(JSON.toJSONString(toExternalMcpPayload(mcpCall, null)), MediaType.APPLICATION_JSON));

                            Object result = executeMcpCall(mcpCall, runtimeContext);
                            String resultJson = JSON.toJSONString(result);
                            emitter.send(SseEmitter.event()
                                    .name("mcp_result")
                                    .data(resultJson, MediaType.APPLICATION_JSON));

                            extraMessages.add(message("assistant", roundContent.toString()));
                            extraMessages.add(message("user", buildMcpResultMessage(mcpCall, resultJson)));
//                            assistantContent.append("\n\nMCP_RESULT: ").append(resultJson).append("\n\n");
                            fullContent.append("\n\nMCP_RESULT: ").append(resultJson).append("\n\n");
                        } else if (isSubTaskCall) {
                            logger.info("do subtask call");
                            SubtaskCall subtaskCall;
                            try {
                                subtaskCall = parseSubtaskCall(mcpCallContent.toString());
                                if (subtaskCall == null) {
                                    throw new IllegalArgumentException("SUBTASK_CALL 格式不符合要求，必须是 <SUBTASK_CALL>{...}</SUBTASK_CALL>");
                                }
                            } catch (RuntimeException ex) {
                                if (mcpCorrectionUsed.compareAndSet(false, true)) {
                                    logger.info("subtask call parse failed, asking model to correct format: {}", ex.getMessage());
                                    extraMessages.add(message("assistant", mcpCallContent.toString()));
                                    extraMessages.add(message("user", buildSubtaskCorrectionMessage(mcpCallContent.toString(), ex)));
                                    fullContent.setLength(0);
                                    mcpCallContent.setLength(0);
                                    return true;
                                }
                                throw ex;
                            }

                            emitter.send(SseEmitter.event()
                                    .name("subtask_call")
                                    .data(JSON.toJSONString(toExternalSubtaskPayload(subtaskCall)), MediaType.APPLICATION_JSON));

                            String resultJson = executeSubtaskCall(subtaskCall, request, provider, chatModel, runtimeContext);
                            emitter.send(SseEmitter.event()
                                    .name("subtask_result")
                                    .data(resultJson, MediaType.APPLICATION_JSON));

                            extraMessages.add(message("assistant", roundContent.toString()));
                            extraMessages.add(message("user", buildSubtaskResultMessage(subtaskCall, resultJson)));
                            fullContent.append("\n\nSUBTASK_RESULT: ").append(resultJson).append("\n\n");
                        }
                    }
                    return true;
                });

                logger.info("raw out: {}", rawOut.toString());

                if (startMatchMcpCall.get()) {
                    sendToken(emitter, mcpCallContent.toString());
                }

//                assistantContent.append(roundContent);
                assistantContent.append(fullContent);

                if (round == MAX_MCP_CALL_ROUNDS) {
                    throw new IllegalStateException("MCP 调用轮次超过限制: " + MAX_MCP_CALL_ROUNDS);
                }

                if (!haveToolCall.get()) {
                    break;
                }
            }

            chatConversationService.saveMessage(conversation.getId(), "assistant", sanitizeAssistantContentForUser(assistantContent.toString()));
            emitter.send(SseEmitter.event()
                    .name("done")
                    .data("[DONE]", MediaType.TEXT_PLAIN));
            emitter.complete();
        } catch (Exception ex) {
            completeWithError(emitter, ex);
        }
    }

    private void streamOllama(ChatRequest request, ModelProvider provider, AiModel chatModel, SseEmitter emitter,
                              ChatRuntimeContext runtimeContext, List<Map<String, String>> extraMessages,
                              StringBuilder assistantContent, boolean emitTokens, TokenOutCallBack callBack) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", chatModel.getModelKey());
        body.put("stream", true);
        body.put("messages", buildMessages(request, provider, chatModel, runtimeContext, extraMessages));
        applyExtraParams(body, chatModel.getExtraParams());
        streamOllamaBody(provider, emitter, body, assistantContent, emitTokens, callBack);
    }

    private void streamOllamaMessages(ModelProvider provider, AiModel chatModel, List<Map<String, String>> messages,
                                      StringBuilder assistantContent, TokenOutCallBack callBack) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", chatModel.getModelKey());
        body.put("stream", true);
        body.put("messages", messages);
        applyExtraParams(body, chatModel.getExtraParams());
        streamOllamaBody(provider, null, body, assistantContent, false, callBack);
    }

    private void streamOllamaBody(ModelProvider provider, SseEmitter emitter, Map<String, Object> body,
                                  StringBuilder assistantContent, boolean emitTokens,
                                  TokenOutCallBack callBack) throws IOException {
        String url = appendPath(defaultIfBlank(provider.getBaseUrl(), DEFAULT_OLLAMA_BASE_URL), "/api/chat");
        HttpURLConnection connection = openPostConnection(url, provider.getApiKey());
        writeJson(connection, body);
        ensureSuccess(connection);

        BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    continue;
                }
                logger.info(line);
                JSONObject node = JSON.parseObject(line);
                JSONObject message = node.getJSONObject("message");
                String content = message == null ? null : message.getString("content");
                if (!isBlank(content)) {
                    assistantContent.append(content);
                    if (callBack != null) {
                        callBack.onTokenOut(content, Boolean.TRUE.equals(node.getBoolean("done")));
                    } else {
                        if (emitTokens && emitter != null) {
                            sendToken(emitter, content);
                        }
                    }
                }
                if (Boolean.TRUE.equals(node.getBoolean("done"))) {
                    break;
                }
            }
        } finally {
            reader.close();
            connection.disconnect();
        }
    }

    private void streamOpenAi(ChatRequest request, ModelProvider provider, AiModel chatModel, SseEmitter emitter,
                              ChatRuntimeContext runtimeContext, List<Map<String, String>> extraMessages,
                              StringBuilder assistantContent, boolean emitTokens, TokenOutCallBack callBack) throws IOException {
        if (isBlank(provider.getApiKey())) {
            throw new IllegalArgumentException("OpenAI 模型提供商未配置 apiKey");
        }

        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", chatModel.getModelKey());
        body.put("stream", true);
        body.put("messages", buildMessages(request, provider, chatModel, runtimeContext, extraMessages));
        applyExtraParams(body, chatModel.getExtraParams());
        streamOpenAiBody(provider, emitter, body, assistantContent, emitTokens, callBack);
    }

    private void streamOpenAiMessages(ModelProvider provider, AiModel chatModel, List<Map<String, String>> messages,
                                      StringBuilder assistantContent, TokenOutCallBack callBack) throws IOException {
        if (isBlank(provider.getApiKey())) {
            throw new IllegalArgumentException("OpenAI 模型提供商未配置 apiKey");
        }

        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("model", chatModel.getModelKey());
        body.put("stream", true);
        body.put("messages", messages);
        applyExtraParams(body, chatModel.getExtraParams());
        streamOpenAiBody(provider, null, body, assistantContent, false, callBack);
    }

    private void streamOpenAiBody(ModelProvider provider, SseEmitter emitter, Map<String, Object> body,
                                  StringBuilder assistantContent, boolean emitTokens,
                                  TokenOutCallBack callBack) throws IOException {
        String url = appendPath(defaultIfBlank(provider.getBaseUrl(), DEFAULT_OPENAI_BASE_URL), "/chat/completions");
        HttpURLConnection connection = openPostConnection(url, provider.getApiKey());
        writeJson(connection, body);
        ensureSuccess(connection);

        BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = reader.readLine()) != null) {
//                logger.info(line);
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring("data:".length()).trim();
                if ("[DONE]".equals(data)) {
                    if (callBack != null) {
                        callBack.onTokenOut("", true);
                    }
                    break;
                }
                JSONObject node = JSON.parseObject(data);
                JSONArray choices = node.getJSONArray("choices");
                if (choices == null || choices.isEmpty()) {
                    continue;
                }
                JSONObject delta = choices.getJSONObject(0).getJSONObject("delta");
                String content = delta == null ? null : delta.getString("content");
                if (!isBlank(content)) {
                    assistantContent.append(content);
                    if (callBack != null) {
                        callBack.onTokenOut(content, false);
                    } else {
                        if (emitTokens && emitter != null) {
                            sendToken(emitter, content);
                        }
                    }
                }
            }
        } finally {
            reader.close();
            connection.disconnect();
        }
    }

    private HttpURLConnection openPostConnection(String url, String apiKey) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(0);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "text/event-stream, application/x-ndjson, application/json");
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
            BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(connection.getErrorStream(), StandardCharsets.UTF_8));
            try {
                StringBuilder errorBody = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    errorBody.append(line);
                }
                throw new IOException("模型接口调用失败，HTTP " + status + ": " + errorBody.toString());
            } finally {
                reader.close();
            }
        }
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> message = new LinkedHashMap<String, String>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private List<Map<String, String>> buildMessages(ChatRequest request, ModelProvider provider, AiModel chatModel,
                                                    ChatRuntimeContext runtimeContext) {
        return buildMessages(request, provider, chatModel, runtimeContext, Collections.<Map<String, String>>emptyList());
    }

    private List<Map<String, String>> buildMessages(ChatRequest request, ModelProvider provider, AiModel chatModel,
                                                    ChatRuntimeContext runtimeContext,
                                                    List<Map<String, String>> extraMessages) {
        String systemPrompt = buildSystemPrompt(runtimeContext);
        List<ChatMessage> history = chatConversationService.listMessages(request.getConversationId());
        List<Map<String, String>> messages = buildMessagesFromParts(systemPrompt, null, history, request, extraMessages);
        ContextLengthService.ContextLength length = contextLengthService.estimate(chatModel, provider, messages);
        if (!length.isShouldCompress()) {
            logger.info("chat context length conversationId={} model={} inputTokens={} limitTokens={} reservedOutputTokens={} triggerTokens={} compressed=false mode={}",
                    request.getConversationId(), chatModel.getModelKey(), length.getInputTokens(), length.getLimitTokens(),
                    length.getReservedOutputTokens(), length.getTriggerTokens(), length.getEstimationMode());
            logger.info(JSONObject.toJSONString(messages));
            return messages;
        }

        ChatContextCompressionService.CompressionResult compressionResult =
                chatContextCompressionService.compressIfNeeded(request.getConversationId(), chatModel, provider, history, messages, length);
        ChatContextSummary summary = compressionResult.getSummary();
        List<ChatMessage> recentRawMessages = chatContextCompressionService.recentRawMessages(history, summary);
        List<Map<String, String>> compressedMessages =
                buildMessagesFromParts(systemPrompt, summary, recentRawMessages, request, extraMessages);
        ContextLengthService.ContextLength compressedLength = contextLengthService.estimate(chatModel, provider, compressedMessages);
        while (compressedLength.isShouldCompress() && recentRawMessages.size() > 1) {
            recentRawMessages.remove(0);
            compressedMessages = buildMessagesFromParts(systemPrompt, summary, recentRawMessages, request, extraMessages);
            compressedLength = contextLengthService.estimate(chatModel, provider, compressedMessages);
        }
        logger.info("chat context length conversationId={} model={} inputTokens={} limitTokens={} reservedOutputTokens={} triggerTokens={} compressed={} summaryTokens={} mode={}",
                request.getConversationId(), chatModel.getModelKey(), compressedLength.getInputTokens(), compressedLength.getLimitTokens(),
                compressedLength.getReservedOutputTokens(), compressedLength.getTriggerTokens(), compressionResult.isCompressed(),
                summary == null ? 0 : summary.getSummaryEstimatedTokens(), compressedLength.getEstimationMode());
        logger.info(JSONObject.toJSONString(compressedMessages));
        return compressedMessages;
    }

    private List<Map<String, String>> buildMessagesFromParts(String systemPrompt, ChatContextSummary summary,
                                                             List<ChatMessage> history, ChatRequest request,
                                                             List<Map<String, String>> extraMessages) {
        List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
        messages.add(message("system", systemPrompt));
        if (summary != null && !isBlank(summary.getSummaryContent())) {
            messages.add(message("system", "以下是较早对话的压缩摘要。它代表真实历史，请在后续回答中保持一致：\n"
                    + summary.getSummaryContent()));
        }
        if (history != null) {
            for (int i = 0; i < history.size(); i++) {
                ChatMessage chatMessage = history.get(i);
                if ("user".equals(chatMessage.getRole()) || "assistant".equals(chatMessage.getRole())) {
                    String content = chatMessage.getContent();
                    if (i == history.size() - 1 && "user".equals(chatMessage.getRole())) {
                        content = request.getMessage();
                    }
                    appendHistoryMessageForModel(messages, chatMessage.getRole(), content);
                }
            }
        }
        if (extraMessages != null && !extraMessages.isEmpty()) {
            messages.addAll(extraMessages);
        }
        return messages;
    }

    private void appendHistoryMessageForModel(List<Map<String, String>> messages, String role, String content) {
        if ("assistant".equals(role)) {
            messages.addAll(splitAssistantHistoryMessagesForModel(content));
            return;
        }
        messages.add(message(role, content));
    }

    List<Map<String, String>> splitAssistantHistoryMessagesForModel(String content) {
        List<Map<String, String>> original = new ArrayList<Map<String, String>>();
        original.add(message("assistant", content));
        if (isBlank(content)
                || (!content.contains("<MCP_CALL>")
                && !content.contains("<SUBTASK_CALL>")
                && !content.contains("MCP_RESULT:")
                && !content.contains("MCP_REJECTED:")
                && !content.contains("SUBTASK_RESULT:"))) {
            return original;
        }
        if (content.contains("<MCP_CALL>") && !MCP_CALL_HISTORY_PATTERN.matcher(content).find()) {
            return original;
        }
        if (content.contains("<SUBTASK_CALL>") && !SUBTASK_CALL_HISTORY_PATTERN.matcher(content).find()) {
            return original;
        }

        try {
            List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
            Matcher matcher = MCP_HISTORY_EVENT_PATTERN.matcher(content);
            int cursor = 0;
            boolean matched = false;
            McpCall lastMcpCall = null;
            SubtaskCall lastSubtaskCall = null;
            while (matcher.find()) {
                matched = true;
                appendAssistantText(messages, content.substring(cursor, matcher.start()));
                if (matcher.group(1) != null) {
                    String callJson = matcher.group(1).trim();
                    JSONObject callNode = JSON.parseObject(callJson);
                    lastMcpCall = parseMcpCallNode(callNode);
                    messages.add(message("assistant", "<MCP_CALL>" + callJson + "</MCP_CALL>"));
                } else if (matcher.group(2) != null) {
                    String callJson = matcher.group(2).trim();
                    JSONObject callNode = JSON.parseObject(callJson);
                    lastSubtaskCall = parseSubtaskCallNode(callNode);
                    if (lastSubtaskCall == null) {
                        return original;
                    }
                    messages.add(message("assistant", "<SUBTASK_CALL>" + callJson + "</SUBTASK_CALL>"));
                } else if (matcher.group(3) != null) {
                    String resultJson = matcher.group(3).trim();
                    if (isBlank(resultJson)) {
                        return original;
                    }
                    JSON.parse(resultJson);
                    messages.add(message("user", buildMcpResultHistoryMessage(lastMcpCall, resultJson)));
                    lastMcpCall = null;
                } else if (matcher.group(4) != null) {
                    String rejectedJson = matcher.group(4).trim();
                    JSONObject rejectedNode = JSON.parseObject(rejectedJson);
                    McpCall rejectedCall = parseMcpCallNode(rejectedNode);
                    if (rejectedCall == null) {
                        rejectedCall = lastMcpCall;
                    }
                    messages.add(message("user", buildMcpRejectedHistoryMessage(rejectedCall, rejectedJson)));
                    lastMcpCall = null;
                } else if (matcher.group(5) != null) {
                    String resultJson = matcher.group(5).trim();
                    if (isBlank(resultJson)) {
                        return original;
                    }
                    JSON.parse(resultJson);
                    messages.add(message("user", buildSubtaskResultHistoryMessage(lastSubtaskCall, resultJson)));
                    lastSubtaskCall = null;
                }
                cursor = matcher.end();
            }
            if (!matched) {
                return original;
            }
            appendAssistantText(messages, content.substring(cursor));
            return messages.isEmpty() ? original : messages;
        } catch (Exception ex) {
            logger.warn("failed to split assistant MCP history, falling back to original assistant message", ex);
            return original;
        }
    }

    private void appendAssistantText(List<Map<String, String>> messages, String content) {
        if (!isBlank(content)) {
            messages.add(message("assistant", content.trim()));
        }
    }

    private String buildMcpResultHistoryMessage(McpCall mcpCall, String resultJson) {
        if (mcpCall != null) {
            return buildMcpResultMessage(mcpCall, resultJson);
        }
        return "MCP 工具调用已完成。请基于工具结果回答用户，不要再次输出 MCP_CALL，除非仍必须继续调用工具。\n"
                + "result(JSON): " + resultJson;
    }

    private String buildMcpRejectedHistoryMessage(McpCall mcpCall, String rejectedJson) {
        if (mcpCall != null) {
            return buildMcpRejectedMessage(mcpCall);
        }
        return "用户已拒绝执行本次 MCP 工具调用。不要再次请求同一个工具调用，请说明无法执行的原因，并给出不依赖该工具的下一步建议。\n"
                + "rejected(JSON): " + rejectedJson;
    }

    private String buildSubtaskResultHistoryMessage(SubtaskCall subtaskCall, String resultJson) {
        if (subtaskCall != null) {
            return buildSubtaskResultMessage(subtaskCall, resultJson);
        }
        return "Subtask 子任务已完成。请基于子任务结果继续主流程判断。\n"
                + "result(JSON): " + resultJson;
    }

    private String buildSystemPrompt(ChatRuntimeContext runtimeContext) {
        List<McpServerConfig> enabledMcpServers = runtimeContext == null || runtimeContext.mcpServers == null
                ? Collections.<McpServerConfig>emptyList()
                : runtimeContext.mcpServers;
        Set<Long> serverScopedMcpIds = new LinkedHashSet<Long>();
        StringBuilder serversPrompt = new StringBuilder();
        if (runtimeContext != null && runtimeContext.servers != null && !runtimeContext.servers.isEmpty()) {
            serversPrompt.append("用户拥有的服务器如下。涉及命令执行或服务器状态查询时，请根据用户消息选择最合适的服务器；如果无法判断具体目标，请先澄清。");
            for (ServerInfo server : runtimeContext.servers) {
                serversPrompt.append("\n- ").append(displayServerName(server));
                if (server.getTags() != null && !server.getTags().isEmpty()) {
                    serversPrompt.append(" tags=").append(JSON.toJSONString(server.getTags()));
                }
                if (!isBlank(server.getRemark())) {
                    serversPrompt.append(" remark=").append(server.getRemark());
                }
                McpServerConfig agentServiceMcp = findAgentServiceMcp(server, enabledMcpServers);
                if (agentServiceMcp == null) {
                    serversPrompt.append("\n  服务器自带 mcptools: 无");
                } else {
                    appendMcpServerPrompt(serversPrompt, agentServiceMcp, "  ");
                    if (agentServiceMcp.getId() != null) {
                        serverScopedMcpIds.add(agentServiceMcp.getId());
                    }
                }
            }
        } else {
            serversPrompt.append("当前没有可用服务器。涉及命令执行时，请先要求用户配置或选择服务器。");
        }
        StringBuilder mcpPrompt = new StringBuilder();
        appendOtherMcpPrompt(mcpPrompt, enabledMcpServers, serverScopedMcpIds);
        StringBuilder skillsPrompt = new StringBuilder();
        List<ChatSkill> skills = runtimeContext == null ? null : runtimeContext.skills;
        if (skills != null && !skills.isEmpty()) {
            skillsPrompt.append("已启用 skills：");
            for (ChatSkill skill : skills) {
                skillsPrompt.append("\n- ").append(skill.getName()).append("：").append(skill.getDescription());
                skillsPrompt.append("\n  ").append(skill.getSystemPrompt());
            }
        }
        Map<String, String> variables = new LinkedHashMap<String, String>();
        variables.put("servers", serversPrompt.toString());
        variables.put("mcp_tools", mcpPrompt.toString());
        variables.put("skills", skillsPrompt.toString());
        return systemPromptTemplateService.renderChatSystemPrompt(variables);
    }

    private void appendOtherMcpPrompt(StringBuilder prompt, List<McpServerConfig> enabledMcpServers, Set<Long> serverScopedMcpIds) {
        if (enabledMcpServers == null || enabledMcpServers.isEmpty()) {
            return;
        }
        prompt.append("其他已启用 MCP 工具清单。仅在没有合适的服务器自带 MCP，或用户问题不绑定具体服务器时使用：");

        boolean hasOtherMcp = false;
        for (McpServerConfig server : enabledMcpServers) {
            if (server.getId() != null && serverScopedMcpIds.contains(server.getId())) {
                continue;
            }
            if (!hasOtherMcp) {
                hasOtherMcp = true;
            }
            appendMcpServerPrompt(prompt, server, "");
        }
        if (!hasOtherMcp) {
            prompt.setLength(0);
        }
    }

    private McpServerConfig findAgentServiceMcp(ServerInfo server, List<McpServerConfig> enabledMcpServers) {
        if (server == null || server.getId() == null || enabledMcpServers == null) {
            return null;
        }
        for (McpServerConfig mcpServer : enabledMcpServers) {
            if (McpService.SOURCE_TYPE_AGENT_SERVICE.equals(mcpServer.getSourceType())
                    && server.getId().equals(mcpServer.getSourceServerId())) {
                return mcpServer;
            }
        }
        return null;
    }

    private void appendMcpServerPrompt(StringBuilder prompt, McpServerConfig server, String indent) {
        prompt.append("\n").append(indent).append("服务器自带或已启用 mcptools:");
        prompt.append("\n").append(indent).append("- MCP服务：").append(displayServerName(server))
                .append(" (serverCode=").append(server.getCode())
                .append(", transport=").append(server.getTransportType()).append(")");
        if (server.getTools() == null || server.getTools().isEmpty()) {
            prompt.append("\n").append(indent).append("  tools: []");
            return;
        }
        prompt.append("\n").append(indent).append("  tools:");
        for (Map<String, Object> tool : server.getTools()) {
            prompt.append("\n").append(indent).append("  - ").append(tool.get("name"));
            Object description = tool.get("description");
            if (description != null) {
                prompt.append(": ").append(description);
            }
        }
    }

    private List<Map<String, String>> toSkillPayload(List<ChatSkill> skills) {
        List<Map<String, String>> payload = new ArrayList<Map<String, String>>();
        if (skills == null) {
            return payload;
        }
        for (ChatSkill skill : skills) {
            Map<String, String> item = new LinkedHashMap<String, String>();
            item.put("key", skill.getKey());
            item.put("name", skill.getName());
            item.put("description", skill.getDescription());
            payload.add(item);
        }
        return payload;
    }

    private List<Map<String, Object>> toMcpPayload(List<McpServerConfig> servers) {
        List<Map<String, Object>> payload = new ArrayList<Map<String, Object>>();
        if (servers == null) {
            return payload;
        }
        for (McpServerConfig server : servers) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", server.getId());
            item.put("name", displayServerName(server));
            item.put("transportType", server.getTransportType().toValue());
            if (McpService.SOURCE_TYPE_AGENT_SERVICE.equals(server.getSourceType())) {
                item.put("serverId", server.getSourceServerId());
                item.put("agentService", true);
            }
            payload.add(item);
        }
        return payload;
    }

    private List<Map<String, Object>> toServerPayload(List<ServerInfo> servers) {
        List<Map<String, Object>> payload = new ArrayList<Map<String, Object>>();
        if (servers == null) {
            return payload;
        }
        for (ServerInfo server : servers) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", server.getId());
            item.put("name", server.getName());
            item.put("host", server.getHost());
            item.put("tags", server.getTags());
            payload.add(item);
        }
        return payload;
    }

    private void streamModel(ChatRequest request, ModelProvider provider, AiModel chatModel, SseEmitter emitter,
                             ChatRuntimeContext runtimeContext, List<Map<String, String>> extraMessages,
                             StringBuilder assistantContent, boolean emitTokens, TokenOutCallBack callBack) throws IOException {
        if (provider.getType() == ModelProviderType.OLLAMA) {
            streamOllama(request, provider, chatModel, emitter, runtimeContext, extraMessages, assistantContent, emitTokens, callBack);
        } else if (provider.getType() == ModelProviderType.OPENAI) {
            streamOpenAi(request, provider, chatModel, emitter, runtimeContext, extraMessages, assistantContent, emitTokens, callBack);
        } else {
            throw new IllegalArgumentException("不支持的模型提供商类型: " + provider.getType());
        }
    }

    private void streamModelMessages(ModelProvider provider, AiModel chatModel, List<Map<String, String>> messages,
                                     StringBuilder assistantContent, TokenOutCallBack callBack) throws IOException {
        if (provider.getType() == ModelProviderType.OLLAMA) {
            streamOllamaMessages(provider, chatModel, messages, assistantContent, callBack);
        } else if (provider.getType() == ModelProviderType.OPENAI) {
            streamOpenAiMessages(provider, chatModel, messages, assistantContent, callBack);
        } else {
            throw new IllegalArgumentException("不支持的模型提供商类型: " + provider.getType());
        }
    }

    private ChatRuntimeContext resolveRuntimeContext(ChatRequest request) {
        List<ServerInfo> targetServers = resolveTargetServers(request);

        ChatRuntimeContext runtimeContext = new ChatRuntimeContext();
        runtimeContext.servers = targetServers;
        runtimeContext.mcpServers = mcpService.listEnabled();
        runtimeContext.skills = chatSkillService.resolveSkills(request);
        return runtimeContext;
    }

    private List<ServerInfo> resolveTargetServers(ChatRequest request) {
        List<Long> requestedServerIds = request.getServerIds();
        if (requestedServerIds != null && !requestedServerIds.isEmpty()) {
            return serverService.getRequired(requestedServerIds);
        }

        String message = normalize(request.getMessage());
        if (isBlank(message)) {
            return new ArrayList<ServerInfo>();
        }

        if (isAllServersIntent(message)) {
            return serverService.list();
        }

        List<ServerInfo> allServers = serverService.list();
        List<ServerInfo> matched = new ArrayList<ServerInfo>();
        for (ServerInfo server : allServers) {
            if (matchesServer(message, server)) {
                matched.add(server);
            }
        }
        return matched.isEmpty() ? allServers : matched;
    }

    private boolean matchesServer(String normalizedMessage, ServerInfo server) {
        if (server == null) {
            return false;
        }
        if (containsNormalized(normalizedMessage, server.getName())
                || containsNormalized(normalizedMessage, server.getHost())
                || matchesServerId(normalizedMessage, server.getId())) {
            return true;
        }
        if (server.getTags() != null) {
            for (String tag : server.getTags()) {
                if (containsNormalized(normalizedMessage, tag)) {
                    return true;
                }
            }
        }
        return containsNormalized(normalizedMessage, server.getRemark());
    }

    private boolean containsNormalized(String normalizedMessage, String candidate) {
        if (isBlank(candidate)) {
            return false;
        }
        String normalizedCandidate = normalize(candidate);
        return !isBlank(normalizedCandidate) && normalizedMessage.contains(normalizedCandidate);
    }

    private boolean matchesServerId(String normalizedMessage, Long serverId) {
        if (serverId == null) {
            return false;
        }
        String id = String.valueOf(serverId);
        return normalizedMessage.contains("server " + id)
                || normalizedMessage.contains("server-" + id)
                || normalizedMessage.contains("server_" + id)
                || normalizedMessage.contains("服务器" + id)
                || normalizedMessage.contains(id + "号服务器");
    }

    private boolean isAllServersIntent(String normalizedMessage) {
        return normalizedMessage.contains("所有服务器")
                || normalizedMessage.contains("全部服务器")
                || normalizedMessage.contains("全部机器")
                || normalizedMessage.contains("所有机器")
                || normalizedMessage.contains("all servers");
    }

    private McpCall parseMcpCall(String content) {
        logger.info("to parse mcp call: {}", content);
        if (isBlank(content)) {
            return null;
        }
        Matcher matcher = MCP_CALL_PATTERN.matcher(content);
        if (!matcher.matches()) {
            return null;
        }
        JSONObject node = JSON.parseObject(matcher.group(1));
        logger.info("parsed mcp call: {}", node.toJSONString());
        String serverCode = trimToNull(node.getString("serverCode"));
        String toolName = trimToNull(node.getString("toolName"));
        if (serverCode == null || toolName == null) {
            throw new IllegalArgumentException("MCP_CALL 必须包含非空 serverCode 和 toolName");
        }
        Object argumentsNode = node.get("arguments");
        Map<String, Object> arguments = new LinkedHashMap<String, Object>();
        if (argumentsNode instanceof JSONObject) {
            arguments.putAll((JSONObject) argumentsNode);
        } else if (argumentsNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) argumentsNode).entrySet()) {
                arguments.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        } else if (argumentsNode != null) {
            throw new IllegalArgumentException("MCP_CALL arguments 必须是 JSON object");
        }
        return new McpCall(serverCode, toolName, arguments);
    }

    private McpCall parseMcpCallNode(JSONObject node) {
        String serverCode = trimToNull(node.getString("serverCode"));
        String toolName = trimToNull(node.getString("toolName"));
        if (serverCode == null || toolName == null) {
            return null;
        }
        Object argumentsNode = node.get("arguments");
        Map<String, Object> arguments = new LinkedHashMap<String, Object>();
        if (argumentsNode instanceof JSONObject) {
            arguments.putAll((JSONObject) argumentsNode);
        } else if (argumentsNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) argumentsNode).entrySet()) {
                arguments.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return new McpCall(serverCode, toolName, arguments);
    }

    SubtaskCall parseSubtaskCall(String content) {
        logger.info("to parse subtask call: {}", content);
        if (isBlank(content)) {
            return null;
        }
        Matcher matcher = SUBTASK_CALL_PATTERN.matcher(content);
        if (!matcher.matches()) {
            return null;
        }
        JSONObject node = JSON.parseObject(matcher.group(1));
        String subtaskType = trimToNull(node.getString("subtaskType"));
        if (subtaskType == null) {
            throw new IllegalArgumentException("SUBTASK_CALL 必须包含非空 subtaskType");
        }
        Object inputNode = node.get("input");
        Map<String, Object> input = new LinkedHashMap<String, Object>();
        if (inputNode instanceof JSONObject) {
            input.putAll((JSONObject) inputNode);
        } else if (inputNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) inputNode).entrySet()) {
                input.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        } else if (inputNode != null) {
            throw new IllegalArgumentException("SUBTASK_CALL input 必须是 JSON object");
        }
        return new SubtaskCall(subtaskType, input);
    }

    private SubtaskCall parseSubtaskCallNode(JSONObject node) {
        String subtaskType = trimToNull(node.getString("subtaskType"));
        if (subtaskType == null) {
            return null;
        }
        Object inputNode = node.get("input");
        Map<String, Object> input = new LinkedHashMap<String, Object>();
        if (inputNode instanceof JSONObject) {
            input.putAll((JSONObject) inputNode);
        } else if (inputNode instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) inputNode).entrySet()) {
                input.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        } else if (inputNode != null) {
            return null;
        }
        return new SubtaskCall(subtaskType, input);
    }

    private String sanitizeAssistantContentForUser(String content) {
        if (isBlank(content)) {
            return content;
        }
        String sanitized = replaceMcpPayloads(content, MCP_CALL_HISTORY_PATTERN, "<MCP_CALL>", "</MCP_CALL>");
        sanitized = replaceSubtaskPayloads(sanitized);
        return replaceMcpPayloads(sanitized, MCP_REJECTED_HISTORY_PATTERN, "MCP_REJECTED: ", "");
    }

    private String replaceMcpPayloads(String content, Pattern pattern, String prefix, String suffix) {
        Matcher matcher = pattern.matcher(content);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String replacement = matcher.group(0);
            try {
                McpCall mcpCall = parseMcpCallNode(JSON.parseObject(matcher.group(1)));
                if (mcpCall != null) {
                    replacement = prefix + JSON.toJSONString(toExternalMcpPayload(mcpCall, null)) + suffix;
                }
            } catch (Exception ignored) {
                // Keep the original payload when it cannot be parsed.
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private String replaceSubtaskPayloads(String content) {
        Matcher matcher = SUBTASK_CALL_HISTORY_PATTERN.matcher(content);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String replacement = matcher.group(0);
            try {
                SubtaskCall subtaskCall = parseSubtaskCallNode(JSON.parseObject(matcher.group(1)));
                if (subtaskCall != null) {
                    replacement = "<SUBTASK_CALL>" + JSON.toJSONString(toExternalSubtaskPayload(subtaskCall)) + "</SUBTASK_CALL>";
                }
            } catch (Exception ignored) {
                // Keep the original payload when it cannot be parsed.
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private String executeSubtaskCall(SubtaskCall subtaskCall, ChatRequest request, ModelProvider provider,
                                      AiModel chatModel, ChatRuntimeContext parentRuntimeContext) throws IOException {
        ChatRuntimeContext subtaskRuntimeContext = buildSubtaskRuntimeContext(parentRuntimeContext);
        List<Map<String, String>> messages = buildSubtaskMessages(subtaskCall, subtaskRuntimeContext);
        AtomicBoolean correctionUsed = new AtomicBoolean(false);

        for (int round = 0; round <= MAX_MCP_CALL_ROUNDS; round++) {
            StringBuilder content = new StringBuilder();
            streamModelMessages(provider, chatModel, messages, content, null);
            String output = content.toString().trim();
            logger.info("subtask round={} output={}", round, output);

            McpCall mcpCall = tryParseExactMcpCall(output);
            if (mcpCall != null) {
                messages.add(message("assistant", output));
                try {
                    Object result = executeMcpCall(mcpCall, subtaskRuntimeContext);
                    String resultJson = JSON.toJSONString(result);
                    messages.add(message("user", buildMcpResultMessage(mcpCall, resultJson)));
                } catch (RuntimeException ex) {
                    messages.add(message("user", "Subtask MCP 调用被拒绝或失败：" + ex.getMessage()
                            + "\nSubtask 只能使用当前可用通用 MCP，不能访问服务器专属 MCP。请在不编造服务器现场状态的前提下继续分析，最终必须只输出 JSON。"));
                }
                continue;
            }

            if (output.contains("<MCP_CALL>")) {
                messages.add(message("assistant", output));
                messages.add(message("user", "你刚才输出了无法解析或不可用的 MCP_CALL。Subtask 只能使用当前可用通用 MCP，不能访问服务器专属 MCP。请修正后继续，最终必须只输出 JSON。"));
                continue;
            }

            if (output.contains("<SUBTASK_CALL>")) {
                messages.add(message("assistant", output));
                messages.add(message("user", "Subtask 不能再创建 SUBTASK_CALL。请基于已有信息完成分析，最终必须只输出 JSON。"));
                continue;
            }

            try {
                logger.info("subtask messages: " + JSONObject.toJSONString(messages));
                Object parsed = JSON.parse(output);
                return JSON.toJSONString(parsed);
            } catch (RuntimeException ex) {
                if (correctionUsed.compareAndSet(false, true)) {
                    messages.add(message("assistant", output));
                    messages.add(message("user", "你刚才的输出不是合法 JSON。请严格按 subtask-system-prompt.md 要求，只输出一个合法 JSON 对象，不要添加 Markdown、代码块或解释。"));
                    continue;
                }
                throw new IllegalArgumentException("Subtask 返回结果不是合法 JSON: " + ex.getMessage(), ex);
            }
        }

        throw new IllegalStateException("Subtask 调用轮次超过限制: " + MAX_MCP_CALL_ROUNDS);
    }

    private McpCall tryParseExactMcpCall(String output) {
        try {
            return parseMcpCall(output);
        } catch (RuntimeException ex) {
            logger.warn("failed to parse subtask MCP_CALL", ex);
            return null;
        }
    }

    private ChatRuntimeContext buildSubtaskRuntimeContext(ChatRuntimeContext parentRuntimeContext) {
        ChatRuntimeContext subtaskRuntimeContext = new ChatRuntimeContext();
        subtaskRuntimeContext.servers = new ArrayList<ServerInfo>();
        subtaskRuntimeContext.skills = parentRuntimeContext == null || parentRuntimeContext.skills == null
                ? new ArrayList<ChatSkill>()
                : parentRuntimeContext.skills;
        subtaskRuntimeContext.mcpServers = filterGeneralMcpServers(parentRuntimeContext == null
                ? null
                : parentRuntimeContext.mcpServers);
        return subtaskRuntimeContext;
    }

    private List<McpServerConfig> filterGeneralMcpServers(List<McpServerConfig> servers) {
        List<McpServerConfig> result = new ArrayList<McpServerConfig>();
        if (servers == null) {
            return result;
        }
        for (McpServerConfig server : servers) {
            if (!McpService.SOURCE_TYPE_AGENT_SERVICE.equals(server.getSourceType())) {
                result.add(server);
            }
        }
        return result;
    }

    private List<Map<String, String>> buildSubtaskMessages(SubtaskCall subtaskCall, ChatRuntimeContext runtimeContext) {
        Map<String, String> variables = new LinkedHashMap<String, String>();
        variables.put("mcp_tools", buildGeneralMcpPrompt(runtimeContext.mcpServers));
        variables.put("skills", buildSkillsPrompt(runtimeContext.skills));
        variables.put("SUBTASK_INPUT_JSON", JSON.toJSONString(subtaskCall.toPayload()));
        List<Map<String, String>> messages = new ArrayList<Map<String, String>>();
        messages.add(message("system", systemPromptTemplateService.renderSubtaskSystemPrompt(variables)));
        messages.add(message("user", "请执行主流程交给你的 Subtask。现在的时间是：北京时间 " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date())));
        return messages;
    }

    private String buildGeneralMcpPrompt(List<McpServerConfig> servers) {
        StringBuilder prompt = new StringBuilder();
        appendOtherMcpPrompt(prompt, servers, new LinkedHashSet<Long>());
        return prompt.toString();
    }

    private String buildSkillsPrompt(List<ChatSkill> skills) {
        StringBuilder skillsPrompt = new StringBuilder();
        if (skills != null && !skills.isEmpty()) {
            skillsPrompt.append("已启用 skills：");
            for (ChatSkill skill : skills) {
                skillsPrompt.append("\n- ").append(skill.getName()).append("：").append(skill.getDescription());
                skillsPrompt.append("\n  ").append(skill.getSystemPrompt());
            }
        }
        return skillsPrompt.toString();
    }

    private Object executeMcpCall(McpCall mcpCall, ChatRuntimeContext runtimeContext) {
        McpServerConfig target = null;
        List<McpServerConfig> availableServers = runtimeContext == null
                ? Collections.<McpServerConfig>emptyList()
                : runtimeContext.mcpServers;
        for (McpServerConfig server : availableServers) {
            if (mcpCall.serverCode.equals(server.getCode())) {
                target = server;
                break;
            }
        }
        if (target == null) {
            throw new IllegalArgumentException("MCP_CALL 指定的 serverCode 不在本轮动态加载的 MCP 服务中: " + mcpCall.serverCode);
        }

        McpToolCallRequest request = new McpToolCallRequest();
        request.setToolName(mcpCall.toolName);
        request.setArguments(mcpCall.arguments);
        return mcpService.callTool(target.getId(), mcpCall.toolName, request);
    }

    private Map<String, Object> toExternalMcpPayload(McpCall mcpCall, String confirmationId) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        McpServerConfig target = mcpService.findByCode(mcpCall.serverCode);
        if (confirmationId != null) {
            payload.put("confirmationId", confirmationId);
        }
        if (target != null) {
            payload.put("serverName", displayServerName(target));
            if (McpService.SOURCE_TYPE_AGENT_SERVICE.equals(target.getSourceType())) {
                payload.put("serverId", target.getSourceServerId());
                payload.put("agentService", true);
            }
        }
        payload.put("arguments", mcpCall.arguments);
        return payload;
    }

    private Map<String, Object> toExternalSubtaskPayload(SubtaskCall subtaskCall) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("subtaskType", subtaskCall.subtaskType);
        payload.put("input", subtaskCall.input);
        payload.put("status", "running");
        return payload;
    }

    private String displayServerName(McpServerConfig target) {
        String name = target.getName();
        if (name != null && name.endsWith(" Agent Service")) {
            return name.substring(0, name.length() - " Agent Service".length());
        }
        return name;
    }

    private String displayServerName(ServerInfo server) {
        StringBuilder name = new StringBuilder();
        name.append("serverName：").append(defaultIfBlank(server.getName(), "server-" + server.getId())).append("; ");
        if (!isBlank(server.getHost())) {
            name.append("serverHost: ").append(server.getHost());
        }
        return name.toString();
    }

    private PendingMcpConfirmation createPendingMcpConfirmation(McpCall mcpCall) {
        String confirmationId = UUID.randomUUID().toString();
        PendingMcpConfirmation pending = new PendingMcpConfirmation(confirmationId, mcpCall);
        pendingMcpConfirmations.put(confirmationId, pending);
        return pending;
    }

    private boolean awaitMcpConfirmation(PendingMcpConfirmation pending) {
        try {
            return Boolean.TRUE.equals(pending.decision.get(MCP_CONFIRM_TIMEOUT_MINUTES, TimeUnit.MINUTES));
        } catch (Exception ex) {
            pendingMcpConfirmations.remove(pending.confirmationId);
            throw new IllegalStateException("等待 MCP 调用确认超时或失败", ex);
        }
    }

    private boolean canAutoApproveMcpCall(McpCall mcpCall) {
        if (!isShellMcpCall(mcpCall)) {
            return false;
        }
        String command = shellCommand(mcpCall);
        if (isBlank(command)) {
            return false;
        }
        RiskCheckResult risk = commandRiskService.check(command);
        boolean lowRisk = risk.getRiskLevel() == RiskLevel.L0 || risk.getRiskLevel() == RiskLevel.L1;
        if (lowRisk && !risk.isBlocked()) {
            logger.info("auto approving low risk shell MCP call serverCode={} toolName={} riskLevel={} command={}",
                    mcpCall.serverCode, mcpCall.toolName, risk.getRiskLevel(), command);
            return true;
        }
        logger.info("shell MCP call requires confirmation serverCode={} toolName={} riskLevel={} blocked={} command={}",
                mcpCall.serverCode, mcpCall.toolName, risk.getRiskLevel(), risk.isBlocked(), command);
        return false;
    }

    private boolean isShellMcpCall(McpCall mcpCall) {
        if (mcpCall == null || isBlank(mcpCall.toolName)) {
            return false;
        }
        String toolName = mcpCall.toolName.trim().toLowerCase(Locale.ROOT);
        return "shell_tool".equals(toolName) || toolName.contains("shell");
    }

    private String shellCommand(McpCall mcpCall) {
        if (mcpCall == null || mcpCall.arguments == null) {
            return null;
        }
        Object command = mcpCall.arguments.get("command");
        return command == null ? null : String.valueOf(command);
    }

    private String buildMcpResultMessage(McpCall mcpCall, String resultJson) {
        return "MCP 工具调用已完成。请基于工具结果回答用户，不要再次输出 MCP_CALL，除非仍必须继续调用工具。\n"
                + "serverCode: " + mcpCall.serverCode + "\n"
                + "toolName: " + mcpCall.toolName + "\n"
                + "result(JSON): " + resultJson;
    }

    private String buildMcpRejectedMessage(McpCall mcpCall) {
        return "用户已拒绝执行本次 MCP 工具调用。不要再次请求同一个工具调用，请说明无法执行的原因，并给出不依赖该工具的下一步建议。\n"
                + "serverCode: " + mcpCall.serverCode + "\n"
                + "toolName: " + mcpCall.toolName + "\n"
                + "arguments(JSON): " + JSON.toJSONString(mcpCall.arguments);
    }

    private String buildSubtaskResultMessage(SubtaskCall subtaskCall, String resultJson) {
        return "Subtask 子任务已完成。请基于子任务结果继续主流程判断：可以直接回答用户、发起必要的 MCP_CALL，或在目标服务器/操作不明确时向用户澄清。不要再次输出同一个 SUBTASK_CALL，除非仍必须创建新的独立子任务。\n"
                + "subtaskType: " + subtaskCall.subtaskType + "\n"
                + "input(JSON): " + JSON.toJSONString(subtaskCall.input) + "\n"
                + "result(JSON): " + resultJson;
    }

    private String buildMcpCorrectionMessage(String malformedMcpCall, RuntimeException ex) {
        return "你刚才输出的 MCP_CALL 无法被后端解析，错误原因：" + (ex.getMessage() == null ? "格式错误" : ex.getMessage()) + "\n"
                + "请立即重新输出一个且只能输出一个正确格式的 MCP_CALL，不要输出解释、Markdown、代码块、自然语言前后缀或多个 MCP_CALL。\n"
                + "正确格式必须完全符合：<MCP_CALL>{\"serverCode\":\"服务编码\",\"toolName\":\"工具名\",\"arguments\":{}}</MCP_CALL>\n"
                + "字段要求：\n"
                + "- serverCode 必须来自当前系统提示词中列出的 MCP 服务编码。\n"
                + "- toolName 必须来自对应 MCP 服务的 tools 列表。\n"
                + "- arguments 必须是 JSON object，没有参数时使用 {}。\n"
                + "错误的 MCP_CALL 原文：\n"
                + malformedMcpCall;
    }

    private String buildSubtaskCorrectionMessage(String malformedSubtaskCall, RuntimeException ex) {
        return "你刚才输出的 SUBTASK_CALL 无法被后端解析，错误原因：" + (ex.getMessage() == null ? "格式错误" : ex.getMessage()) + "\n"
                + "请立即重新输出一个且只能输出一个正确格式的 SUBTASK_CALL，不要输出解释、Markdown、代码块、自然语言前后缀或多个 SUBTASK_CALL。\n"
                + "正确格式必须完全符合：<SUBTASK_CALL>{\"subtaskType\":\"任务类型\",\"input\":{}}</SUBTASK_CALL>\n"
                + "字段要求：\n"
                + "- subtaskType 必须是系统提示词列出的任务类型之一。\n"
                + "- input 必须是 JSON object。\n"
                + "错误的 SUBTASK_CALL 原文：\n"
                + malformedSubtaskCall;
    }

    private void applyExtraParams(Map<String, Object> body, Map<String, Object> extraParams) {
        if (extraParams == null || extraParams.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : extraParams.entrySet()) {
            String key = entry.getKey();
            if ("model".equals(key) || "stream".equals(key) || "messages".equals(key)) {
                continue;
            }
            body.put(key, entry.getValue());
        }
    }

    private void sendToken(SseEmitter emitter, String token) throws IOException {
//        logger.info("send token {}", token);
        emitter.send(SseEmitter.event()
                .name("token")
                .data(JSONObject.toJSONString(Collections.singletonMap("token", token)), MediaType.TEXT_PLAIN));
    }

    private String appendPath(String baseUrl, String path) {
        String normalizedBaseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalizedBaseUrl + path;
    }

    private void completeWithError(SseEmitter emitter, Exception ex) {
        try {
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(ex.getMessage() == null ? "聊天流处理失败" : ex.getMessage(), MediaType.TEXT_PLAIN));
        } catch (IOException ignored) {
            // Client may have disconnected.
        }
        emitter.completeWithError(ex);
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static class McpCall {
        private final String serverCode;
        private final String toolName;
        private final Map<String, Object> arguments;

        private McpCall(String serverCode, String toolName, Map<String, Object> arguments) {
            this.serverCode = serverCode;
            this.toolName = toolName;
            this.arguments = arguments;
        }

        private Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("serverCode", serverCode);
            payload.put("toolName", toolName);
            payload.put("arguments", arguments);
            return payload;
        }
    }

    static class SubtaskCall {
        private final String subtaskType;
        private final Map<String, Object> input;

        private SubtaskCall(String subtaskType, Map<String, Object> input) {
            this.subtaskType = subtaskType;
            this.input = input;
        }

        private Map<String, Object> toPayload() {
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("subtaskType", subtaskType);
            payload.put("input", input);
            return payload;
        }
    }

    private static class PendingMcpConfirmation {
        private final String confirmationId;
        private final McpCall mcpCall;
        private final CompletableFuture<Boolean> decision = new CompletableFuture<Boolean>();

        private PendingMcpConfirmation(String confirmationId, McpCall mcpCall) {
            this.confirmationId = confirmationId;
            this.mcpCall = mcpCall;
        }

        private Map<String, Object> toPayload() {
            Map<String, Object> payload = mcpCall.toPayload();
            payload.put("confirmationId", confirmationId);
            return payload;
        }
    }

    private static class ChatRuntimeContext {
        private List<ServerInfo> servers = new ArrayList<ServerInfo>();
        private List<McpServerConfig> mcpServers = new ArrayList<McpServerConfig>();
        private List<ChatSkill> skills = new ArrayList<ChatSkill>();
    }
}
