package com.homeagent.backend.controller;

import com.homeagent.backend.api.ApiResponse;
import com.homeagent.backend.dto.CreateServerRequest;
import com.homeagent.backend.dto.TestConnectionResponse;
import com.homeagent.backend.model.ServerInfo;
import com.homeagent.backend.service.ServerService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/servers")
public class ServerController {

    private final ServerService serverService;

    public ServerController(ServerService serverService) {
        this.serverService = serverService;
    }

    @PostMapping
    public ApiResponse<ServerInfo> create(@Valid @RequestBody CreateServerRequest request) {
        return ApiResponse.ok(serverService.create(request));
    }

    @GetMapping
    public ApiResponse<List<ServerInfo>> list() {
        return ApiResponse.ok(serverService.list());
    }

    @PostMapping("/{serverId}/test-connection")
    public ApiResponse<TestConnectionResponse> testConnection(@PathVariable Long serverId) {
        return ApiResponse.ok(serverService.testConnection(serverId));
    }

    @PostMapping("/{serverId}/agent-service/sync")
    public ApiResponse<ServerInfo> syncAgentService(@PathVariable Long serverId) {
        return ApiResponse.ok(serverService.syncAgentService(serverId));
    }
}
