package com.homeagent.backend.controller;

import com.homeagent.backend.api.ApiResponse;
import com.homeagent.backend.dto.McpToolCallRequest;
import com.homeagent.backend.dto.SaveMcpServerRequest;
import com.homeagent.backend.model.McpServerConfig;
import com.homeagent.backend.service.McpService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/mcp")
public class McpAdminController {

    private final McpService mcpService;

    public McpAdminController(McpService mcpService) {
        this.mcpService = mcpService;
    }

    @GetMapping("/servers")
    public ApiResponse<List<McpServerConfig>> listServers() {
        return ApiResponse.ok(mcpService.listAll());
    }

    @PostMapping("/servers")
    public ApiResponse<McpServerConfig> createServer(@Valid @RequestBody SaveMcpServerRequest request) {
        return ApiResponse.ok(mcpService.create(request));
    }

    @PutMapping("/servers/{serverId}")
    public ApiResponse<McpServerConfig> updateServer(@PathVariable Long serverId,
                                                     @Valid @RequestBody SaveMcpServerRequest request) {
        return ApiResponse.ok(mcpService.update(serverId, request));
    }

    @DeleteMapping("/servers/{serverId}")
    public ApiResponse<Void> deleteServer(@PathVariable Long serverId) {
        mcpService.delete(serverId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/servers/{serverId}/enable")
    public ApiResponse<McpServerConfig> enableServer(@PathVariable Long serverId) {
        return ApiResponse.ok(mcpService.enable(serverId));
    }

    @PostMapping("/servers/{serverId}/disable")
    public ApiResponse<McpServerConfig> disableServer(@PathVariable Long serverId) {
        return ApiResponse.ok(mcpService.disable(serverId));
    }

    @PostMapping("/servers/{serverId}/sync-tools")
    public ApiResponse<McpServerConfig> syncTools(@PathVariable Long serverId) {
        return ApiResponse.ok(mcpService.syncTools(serverId));
    }

    @PostMapping("/servers/{serverId}/tools/{toolName}/call")
    public ApiResponse<Object> callTool(@PathVariable Long serverId,
                                        @PathVariable String toolName,
                                        @RequestBody(required = false) McpToolCallRequest request) {
        return ApiResponse.ok(mcpService.callTool(serverId, toolName, request));
    }

    @PostMapping("/servers/{serverId}/tools/call")
    public ApiResponse<Object> callTool(@PathVariable Long serverId,
                                        @RequestBody McpToolCallRequest request) {
        return ApiResponse.ok(mcpService.callTool(serverId, request.getToolName(), request));
    }
}
