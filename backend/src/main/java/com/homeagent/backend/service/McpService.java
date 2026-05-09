package com.homeagent.backend.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.homeagent.backend.domain.McpTransportType;
import com.homeagent.backend.dto.McpToolCallRequest;
import com.homeagent.backend.dto.SaveMcpServerRequest;
import com.homeagent.backend.model.McpServerConfig;
import com.homeagent.backend.repository.McpServerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class McpService {

    public static final String SOURCE_TYPE_AGENT_SERVICE = "AGENT_SERVICE";
    public static final String SYNC_STATUS_SUCCESS = "SUCCESS";
    public static final String SYNC_STATUS_FAILED = "FAILED";
    public static final String SYNC_STATUS_PENDING = "PENDING";
    private static final Logger log = LoggerFactory.getLogger(McpService.class);

    private final McpServerRepository mcpServerRepository;

    public McpService(McpServerRepository mcpServerRepository) {
        this.mcpServerRepository = mcpServerRepository;
    }

    @Transactional
    public McpServerConfig create(SaveMcpServerRequest request) {
        McpServerConfig config = toConfig(request);
        validateConfig(config);
        try {
            Long id = mcpServerRepository.insert(config);
            return getRequired(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("MCP 服务编码不能重复");
        }
    }

    @Transactional
    public McpServerConfig update(Long id, SaveMcpServerRequest request) {
        getRequired(id);
        McpServerConfig config = toConfig(request);
        validateConfig(config);
        try {
            mcpServerRepository.update(id, config);
            return getRequired(id);
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("MCP 服务编码不能重复");
        }
    }

    @Transactional
    public void delete(Long id) {
        getRequired(id);
        mcpServerRepository.delete(id);
    }

    @Transactional
    public McpServerConfig enable(Long id) {
        getRequired(id);
        mcpServerRepository.setEnabled(id, true);
        return getRequired(id);
    }

    @Transactional
    public McpServerConfig disable(Long id) {
        getRequired(id);
        mcpServerRepository.setEnabled(id, false);
        return getRequired(id);
    }

    @Transactional
    public McpServerConfig syncTools(Long id) {
        McpServerConfig config = getRequired(id);
        List<Map<String, Object>> tools = fetchTools(config);
        config.setTools(tools);
        config.setLastSyncStatus(SYNC_STATUS_SUCCESS);
        config.setLastSyncError(null);
        mcpServerRepository.update(id, config);
        return getRequired(id);
    }

    public List<McpServerConfig> listAll() {
        return mcpServerRepository.findVisible();
    }

    public List<McpServerConfig> listEnabled() {
        return mcpServerRepository.findEnabled();
    }

    public List<McpServerConfig> findAgentServicesForServers(List<Long> serverIds) {
        List<McpServerConfig> result = new ArrayList<McpServerConfig>();
        if (serverIds == null || serverIds.isEmpty()) {
            return result;
        }
        for (Long serverId : serverIds) {
            if (serverId == null) {
                continue;
            }
            McpServerConfig config = mcpServerRepository.findBySource(SOURCE_TYPE_AGENT_SERVICE, serverId);
            if (config != null && config.isEnabled()) {
                result.add(config);
            }
        }
        return result;
    }

    public McpServerConfig getRequired(Long id) {
        McpServerConfig config = mcpServerRepository.findById(id);
        if (config == null) {
            throw new IllegalArgumentException("MCP 服务不存在: " + id);
        }
        return config;
    }

    public McpServerConfig findByCode(String code) {
        if (isBlank(code)) {
            return null;
        }
        return mcpServerRepository.findByCode(code);
    }

    @Transactional
    public McpServerConfig syncAgentServiceForServer(Long serverId, String serverName, String host) {
        return syncAgentServiceForServer(serverId, serverName, host, null);
    }

    @Transactional
    public McpServerConfig syncAgentServiceForServer(Long serverId, String serverName, String host, String authToken) {
        McpServerConfig config = mcpServerRepository.findBySource(SOURCE_TYPE_AGENT_SERVICE, serverId);
        if (config == null) {
            config = new McpServerConfig();
        }

        config.setName(defaultIfBlank(serverName, host) + " Agent Service");
        config.setCode("server_" + serverId + "_agent_service");
        config.setTransportType(McpTransportType.SSE);
        config.setEndpointUrl("http://" + host + ":8000/sse");
        config.setAuthToken(trimToNull(authToken));
        config.setCommand(null);
        config.setArgs(new ArrayList<String>());
        config.setEnv(new LinkedHashMap<String, String>());
        config.setHeaders(new LinkedHashMap<String, String>());
        config.setEnabled(false);
        config.setVisible(false);
        config.setSourceType(SOURCE_TYPE_AGENT_SERVICE);
        config.setSourceServerId(serverId);
        config.setLastSyncStatus(SYNC_STATUS_PENDING);
        config.setLastSyncError(null);
        config.setRemark("Auto registered agent_service for server " + serverId);

        if (config.getId() == null) {
            Long id = mcpServerRepository.insert(config);
            config = getRequired(id);
        } else {
            mcpServerRepository.update(config.getId(), config);
            config = getRequired(config.getId());
        }

        try {
            List<Map<String, Object>> tools = fetchTools(config);
            config.setTools(tools);
            config.setEnabled(true);
            config.setLastSyncStatus(SYNC_STATUS_SUCCESS);
            config.setLastSyncError(null);
        } catch (RuntimeException ex) {
            config.setEnabled(false);
            config.setLastSyncStatus(SYNC_STATUS_FAILED);
            config.setLastSyncError(truncate(ex.getMessage(), 1000));
        }
        mcpServerRepository.update(config.getId(), config);
        return getRequired(config.getId());
    }

    public Object callTool(Long serverId, String toolName, McpToolCallRequest request) {
        if (isBlank(toolName)) {
            throw new IllegalArgumentException("toolName 不能为空");
        }
        McpServerConfig config = getRequired(serverId);
        if (!config.isEnabled()) {
            throw new IllegalArgumentException("MCP 服务未启用: " + config.getName());
        }
        if (config.getTransportType() == McpTransportType.STDIO) {
            throw new IllegalArgumentException("当前后端暂不托管 stdio MCP 进程，请使用 HTTP/STREAMABLE_HTTP/SSE endpoint 调用");
        }

        Map<String, Object> params = new LinkedHashMap<String, Object>();
        params.put("name", toolName);
        params.put("arguments", request == null || request.getArguments() == null
                ? new LinkedHashMap<String, Object>()
                : request.getArguments());
        return sendJsonRpc(config, "tools/call", params);
    }

    public String buildEnabledMcpPrompt() {
        return buildMcpPrompt(listEnabled());
    }

    public String buildMcpPrompt(List<McpServerConfig> enabledServers) {
        if (enabledServers == null) {
            enabledServers = new ArrayList<McpServerConfig>();
        }
        if (enabledServers.isEmpty()) {
            return "";
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("\n\n当前已启用 MCP 服务。需要调用工具时，必须只输出一个可被后端精确解析的 MCP_CALL 标签，禁止输出解释、Markdown、代码块或任何额外文字。");
        prompt.append("\n格式必须完全符合：<MCP_CALL>{\"serverCode\":\"服务编码\",\"toolName\":\"工具名\",\"arguments\":{}}</MCP_CALL>");
        prompt.append("\n字段要求：serverCode 必须使用下方括号内的服务编码；toolName 必须使用下方 tools 中的工具名；arguments 必须是 JSON object，没有参数时使用 {}。");
        prompt.append("\n工具调用完成后，后端会把 MCP 工具结果作为下一条消息提供给你；拿到结果后再用中文给用户最终答复。");
        prompt.append("\n已启用服务如下：");
        for (McpServerConfig server : enabledServers) {
            prompt.append("\n- ").append(server.getName()).append(" (").append(server.getCode()).append(", ")
                    .append(server.getTransportType()).append(")");
            if (server.getTools() != null && !server.getTools().isEmpty()) {
                prompt.append("\n  tools:");
                for (Map<String, Object> tool : server.getTools()) {
                    prompt.append("\n  - ").append(tool.get("name"));
                    Object description = tool.get("description");
                    if (description != null) {
                        prompt.append(": ").append(description);
                    }
                }
            }
        }
        return prompt.toString();
    }

    private List<Map<String, Object>> fetchTools(McpServerConfig config) {
        if (config.getTransportType() == McpTransportType.STDIO) {
            throw new IllegalArgumentException("当前后端暂不托管 stdio MCP 进程，无法同步 tools/list");
        }
        Object result = sendJsonRpc(config, "tools/list", new LinkedHashMap<String, Object>());
        if (result instanceof JSONObject) {
            JSONObject node = (JSONObject) result;
            Object tools = node.get("tools");
            if (tools instanceof List) {
                return (List<Map<String, Object>>) tools;
            }
        }
        if (result instanceof Map) {
            Object tools = ((Map<?, ?>) result).get("tools");
            if (tools instanceof List) {
                return (List<Map<String, Object>>) tools;
            }
        }
        return new ArrayList<Map<String, Object>>();
    }

    private Object sendJsonRpc(McpServerConfig config, String method, Map<String, Object> params) {
        try {
            if (config.getTransportType() == McpTransportType.SSE) {
                return sendSseJsonRpc(config, method, params);
            }
            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("jsonrpc", "2.0");
            String requestId = UUID.randomUUID().toString();
            body.put("id", requestId);
            body.put("method", method);
            body.put("params", params);

            HttpURLConnection connection = openConnection(config);
            writeJson(connection, body);
            ensureSuccess(connection);
            JSONObject response = readJsonObject(connection, requestId);
            Object error = response.get("error");
            if (error != null) {
                throw new IllegalStateException("MCP 调用失败: " + JSON.toJSONString(error));
            }
            return response.get("result");
        } catch (IOException ex) {
            throw new IllegalStateException("MCP 服务调用失败: " + ex.getMessage(), ex);
        }
    }

    private Object sendSseJsonRpc(McpServerConfig config, String method, Map<String, Object> params) {
        String requestId = UUID.randomUUID().toString();
        HttpURLConnection sseConnection = null;
        BufferedReader sseReader = null;
        try {
            sseConnection = openSseConnection(config);
            ensureSuccess(sseConnection);
            sseReader = new BufferedReader(new java.io.InputStreamReader(sseConnection.getInputStream(), StandardCharsets.UTF_8));

            String messageEndpoint = readSseEndpoint(config, sseReader);
            if (isBlank(messageEndpoint)) {
                throw new IllegalStateException("MCP SSE 服务未返回 message endpoint");
            }

            initializeSseSession(config, messageEndpoint, sseReader);

            Map<String, Object> body = new LinkedHashMap<String, Object>();
            body.put("jsonrpc", "2.0");
            body.put("id", requestId);
            body.put("method", method);
            body.put("params", params);

            HttpURLConnection postConnection = openMessagePostConnection(config, messageEndpoint);
            writeJson(postConnection, body);
            ensureSuccess(postConnection);
            postConnection.disconnect();

            JSONObject response = readSseJsonResponse(sseReader, requestId);
            Object error = response.get("error");
            if (error != null) {
                throw new IllegalStateException("MCP 调用失败: " + JSON.toJSONString(error));
            }
            return response.get("result");
        } catch (IOException ex) {
            throw new IllegalStateException("MCP SSE 服务调用失败: " + ex.getMessage(), ex);
        } finally {
            if (sseReader != null) {
                try {
                    sseReader.close();
                } catch (IOException ignored) {
                    // ignore close failure
                }
            }
            if (sseConnection != null) {
                sseConnection.disconnect();
            }
        }
    }

    private void initializeSseSession(McpServerConfig config, String messageEndpoint, BufferedReader sseReader) throws IOException {
        String initializeId = UUID.randomUUID().toString();
        Map<String, Object> capabilities = new LinkedHashMap<String, Object>();
        Map<String, Object> clientInfo = new LinkedHashMap<String, Object>();
        clientInfo.put("name", "home-agent-backend");
        clientInfo.put("version", "0.1.0");

        Map<String, Object> params = new LinkedHashMap<String, Object>();
        params.put("protocolVersion", "2024-11-05");
        params.put("capabilities", capabilities);
        params.put("clientInfo", clientInfo);

        Map<String, Object> initializeBody = new LinkedHashMap<String, Object>();
        initializeBody.put("jsonrpc", "2.0");
        initializeBody.put("id", initializeId);
        initializeBody.put("method", "initialize");
        initializeBody.put("params", params);

        HttpURLConnection initializeConnection = openMessagePostConnection(config, messageEndpoint);
        writeJson(initializeConnection, initializeBody);
        ensureSuccess(initializeConnection);
        initializeConnection.disconnect();
        JSONObject initializeResponse = readSseJsonResponse(sseReader, initializeId);
        if (initializeResponse.get("error") != null) {
            throw new IllegalStateException("MCP initialize 失败: " + JSON.toJSONString(initializeResponse.get("error")));
        }

        Map<String, Object> initializedBody = new LinkedHashMap<String, Object>();
        initializedBody.put("jsonrpc", "2.0");
        initializedBody.put("method", "notifications/initialized");
        initializedBody.put("params", new LinkedHashMap<String, Object>());

        HttpURLConnection initializedConnection = openMessagePostConnection(config, messageEndpoint);
        writeJson(initializedConnection, initializedBody);
        ensureSuccess(initializedConnection);
        initializedConnection.disconnect();
    }

    private HttpURLConnection openSseConnection(McpServerConfig config) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(config.getEndpointUrl()).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(60000);
        connection.setRequestProperty("Accept", "text/event-stream");
        applyHeaders(connection, config);
        return connection;
    }

    private HttpURLConnection openMessagePostConnection(McpServerConfig config, String messageEndpoint) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(resolveUrl(config.getEndpointUrl(), messageEndpoint)).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(60000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json, text/event-stream");
        applyHeaders(connection, config);
        return connection;
    }

    private String readSseEndpoint(McpServerConfig config, BufferedReader reader) throws IOException {
        SseEvent event;
        while ((event = readSseEvent(reader)) != null) {
            if ("endpoint".equals(event.name)) {
                return event.data;
            }
            if (!isBlank(event.data) && event.data.contains("endpoint")) {
                JSONObject node = JSON.parseObject(event.data);
                String endpoint = node.getString("endpoint");
                if (!isBlank(endpoint)) {
                    return endpoint;
                }
            }
        }
        return null;
    }

    private JSONObject readSseJsonResponse(BufferedReader reader, String requestId) throws IOException {
        SseEvent event;
        while ((event = readSseEvent(reader)) != null) {
            if (isBlank(event.data)) {
                continue;
            }
            JSONObject response = JSON.parseObject(event.data);
            Object id = response.get("id");
            if (id == null || requestId.equals(String.valueOf(id))) {
                return response;
            }
        }
        throw new IOException("未从 MCP SSE 流读取到 JSON-RPC 响应");
    }

    private SseEvent readSseEvent(BufferedReader reader) throws IOException {
        String eventName = "message";
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                if (data.length() == 0) {
                    eventName = "message";
                    continue;
                }
                return new SseEvent(eventName, data.toString());
            }
            if (line.startsWith("event:")) {
                eventName = line.substring("event:".length()).trim();
            } else if (line.startsWith("data:")) {
                if (data.length() > 0) {
                    data.append('\n');
                }
                data.append(line.substring("data:".length()).trim());
            }
        }
        if (data.length() > 0) {
            return new SseEvent(eventName, data.toString());
        }
        return null;
    }

    private String resolveUrl(String baseUrl, String endpoint) {
        try {
            URI endpointUri = URI.create(endpoint);
            if (endpointUri.isAbsolute()) {
                return endpoint;
            }
            return URI.create(baseUrl).resolve(endpointUri).toString();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("MCP SSE message endpoint 不合法: " + endpoint);
        }
    }

    private HttpURLConnection openConnection(McpServerConfig config) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(config.getEndpointUrl()).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(60000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("Accept", "application/json, text/event-stream");
        applyHeaders(connection, config);
        return connection;
    }

    private void applyHeaders(HttpURLConnection connection, McpServerConfig config) {
        if (config.getHeaders() != null) {
            for (Map.Entry<String, String> entry : config.getHeaders().entrySet()) {
                if (!isBlank(entry.getKey()) && entry.getValue() != null) {
                    connection.setRequestProperty(entry.getKey(), entry.getValue());
                }
            }
        }
        if (!isBlank(config.getAuthToken())) {
            connection.setRequestProperty("Authorization", "Bearer " + config.getAuthToken().trim());
        }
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
            throw new IOException("HTTP " + status + ": " + readBody(connection.getErrorStream()));
        }
    }

    private JSONObject readJsonObject(HttpURLConnection connection, String requestId) throws IOException {
        String body = readBody(connection.getInputStream());
        log.debug("MCP response body: {}", body);
        return parseJsonRpcResponseBody(body, requestId);
    }

    static JSONObject parseJsonRpcResponseBody(String body, String requestId) throws IOException {
        if (isBlankStatic(body)) {
            throw new IOException("MCP 服务返回空响应");
        }
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            return JSON.parseObject(trimmed);
        }

        List<SseEvent> events = parseSseEvents(body);
        for (SseEvent event : events) {
            if (isBlankStatic(event.data)) {
                continue;
            }
            String data = event.data.trim();
            if (!data.startsWith("{")) {
                continue;
            }
            JSONObject response = JSON.parseObject(data);
            Object id = response.get("id");
            if ((isBlankStatic(requestId) && id == null) || (!isBlankStatic(requestId) && requestId.equals(String.valueOf(id)))) {
                return response;
            }
        }
        throw new IOException("未从 MCP Streamable HTTP 响应中读取到匹配的 JSON-RPC 响应");
    }

    private static List<SseEvent> parseSseEvents(String body) {
        List<SseEvent> events = new ArrayList<SseEvent>();
        String eventName = "message";
        StringBuilder data = new StringBuilder();
        String[] lines = body.split("\\r?\\n");
        for (String line : lines) {
            if (line.length() == 0) {
                if (data.length() > 0) {
                    events.add(new SseEvent(eventName, data.toString()));
                    data.setLength(0);
                    eventName = "message";
                }
                continue;
            }
            if (line.startsWith("event:")) {
                eventName = line.substring("event:".length()).trim();
            } else if (line.startsWith("data:")) {
                if (data.length() > 0) {
                    data.append('\n');
                }
                data.append(line.substring("data:".length()).trim());
            }
        }
        if (data.length() > 0) {
            events.add(new SseEvent(eventName, data.toString()));
        }
        return events;
    }

    private String readBody(java.io.InputStream inputStream) throws IOException {
        if (inputStream == null) {
            return "";
        }
        BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(inputStream, StandardCharsets.UTF_8));
        try {
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                if (body.length() > 0) {
                    body.append('\n');
                }
                body.append(line);
            }
            return body.toString();
        } finally {
            reader.close();
        }
    }

    private McpServerConfig toConfig(SaveMcpServerRequest request) {
        McpServerConfig config = new McpServerConfig();
        config.setName(request.getName());
        config.setCode(request.getCode());
        config.setTransportType(request.getTransportType());
        config.setEndpointUrl(request.getEndpointUrl());
        config.setAuthToken(trimToNull(request.getAuthToken()));
        config.setCommand(request.getCommand());
        config.setArgs(request.getArgs());
        config.setEnv(request.getEnv());
        config.setHeaders(request.getHeaders());
        config.setTools(request.getTools());
        config.setEnabled(Boolean.TRUE.equals(request.getEnabled()));
        config.setVisible(true);
        config.setRemark(request.getRemark());
        return config;
    }

    private SaveMcpServerRequest fromConfig(McpServerConfig config) {
        SaveMcpServerRequest request = new SaveMcpServerRequest();
        request.setName(config.getName());
        request.setCode(config.getCode());
        request.setTransportType(config.getTransportType());
        request.setEndpointUrl(config.getEndpointUrl());
        request.setAuthToken(config.getAuthToken());
        request.setCommand(config.getCommand());
        request.setArgs(config.getArgs());
        request.setEnv(config.getEnv());
        request.setHeaders(config.getHeaders());
        request.setTools(config.getTools());
        request.setEnabled(config.isEnabled());
        request.setRemark(config.getRemark());
        return request;
    }

    private void validateConfig(McpServerConfig config) {
        if (config.getTransportType() == null) {
            throw new IllegalArgumentException("MCP transportType 不能为空");
        }
        if (config.getTransportType() == McpTransportType.STDIO) {
            if (isBlank(config.getCommand())) {
                throw new IllegalArgumentException("STDIO MCP 服务必须配置 command");
            }
            return;
        }
        if (isBlank(config.getEndpointUrl())) {
            throw new IllegalArgumentException(config.getTransportType().name() + " MCP 服务必须配置 endpointUrl");
        }
    }

    private boolean isBlank(String value) {
        return isBlankStatic(value);
    }

    private static boolean isBlankStatic(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return isBlank(value) ? defaultValue : value;
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static class SseEvent {
        private final String name;
        private final String data;

        private SseEvent(String name, String data) {
            this.name = name;
            this.data = data;
        }
    }
}
