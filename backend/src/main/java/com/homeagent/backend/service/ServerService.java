package com.homeagent.backend.service;

import com.homeagent.backend.dto.CreateServerRequest;
import com.homeagent.backend.dto.TestConnectionResponse;
import com.homeagent.backend.model.McpServerConfig;
import com.homeagent.backend.model.ServerInfo;
import com.homeagent.backend.repository.ServerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class ServerService {

    private final ServerRepository serverRepository;
    private final McpService mcpService;

    public ServerService(ServerRepository serverRepository, McpService mcpService) {
        this.serverRepository = serverRepository;
        this.mcpService = mcpService;
    }

    @Transactional
    public ServerInfo create(CreateServerRequest request) {
        ServerInfo serverInfo = new ServerInfo();
        serverInfo.setName(request.getName());
        serverInfo.setHost(request.getHost());
        serverInfo.setSshPort(request.getSshPort());
        serverInfo.setSshUser(request.getSshUser());
        serverInfo.setAuthType(request.getAuthType());
        serverInfo.setAgentServiceAuthToken(trimToNull(request.getAgentServiceAuthToken()));
        serverInfo.setTags(request.getTags());
        serverInfo.setRemark(request.getRemark());
        Long serverId = serverRepository.insert(serverInfo);
        ServerInfo created = getRequired(serverId);
        McpServerConfig agentService = mcpService.syncAgentServiceForServer(
                created.getId(), created.getName(), created.getHost(), created.getAgentServiceAuthToken());
        applyAgentService(created, agentService);
        return created;
    }

    public List<ServerInfo> list() {
        List<ServerInfo> servers = serverRepository.findAll();
        for (ServerInfo server : servers) {
            applyAgentService(server, mcpService.findByCode(agentServiceCode(server.getId())));
        }
        return servers;
    }

    public ServerInfo getRequired(Long serverId) {
        ServerInfo serverInfo = serverRepository.findById(serverId);
        if (serverInfo == null) {
            throw new IllegalArgumentException("服务器不存在: " + serverId);
        }
        return serverInfo;
    }

    public List<ServerInfo> getRequired(List<Long> serverIds) {
        List<ServerInfo> result = new ArrayList<ServerInfo>();
        for (Long serverId : serverIds) {
            result.add(getRequired(serverId));
        }
        return result;
    }

    public TestConnectionResponse testConnection(Long serverId) {
        ServerInfo serverInfo = getRequired(serverId);
        TestConnectionResponse response = new TestConnectionResponse();
        response.setSuccess(true);
        response.setHostname(serverInfo.getName() + ".local");
        response.setUser(serverInfo.getSshUser());
        response.setLatencyMs(80);
        return response;
    }

    @Transactional
    public ServerInfo syncAgentService(Long serverId) {
        ServerInfo serverInfo = getRequired(serverId);
        McpServerConfig agentService = mcpService.syncAgentServiceForServer(
                serverInfo.getId(), serverInfo.getName(), serverInfo.getHost(), serverInfo.getAgentServiceAuthToken());
        applyAgentService(serverInfo, agentService);
        return serverInfo;
    }

    private void applyAgentService(ServerInfo serverInfo, McpServerConfig agentService) {
        if (agentService == null) {
            serverInfo.setAgentServiceStatus("MISSING");
            serverInfo.setAgentServiceEndpoint("http://" + serverInfo.getHost() + ":8000/sse");
            serverInfo.setAgentServiceLastError(null);
            return;
        }
        serverInfo.setAgentServiceStatus(agentService.getLastSyncStatus());
        serverInfo.setAgentServiceEndpoint(agentService.getEndpointUrl());
        serverInfo.setAgentServiceLastError(agentService.getLastSyncError());
    }

    private String agentServiceCode(Long serverId) {
        return "server_" + serverId + "_agent_service";
    }

    private String trimToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
