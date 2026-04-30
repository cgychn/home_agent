package com.homeagent.backend.controller;

import com.homeagent.backend.api.ApiResponse;
import com.homeagent.backend.dto.ConfirmExecuteRequest;
import com.homeagent.backend.dto.GenerateCommandRequest;
import com.homeagent.backend.model.CommandTask;
import com.homeagent.backend.service.CommandService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

@Validated
@RestController
@RequestMapping("/api/command")
public class CommandController {

    private final CommandService commandService;

    public CommandController(CommandService commandService) {
        this.commandService = commandService;
    }

    @PostMapping("/generate")
    public ApiResponse<CommandTask> generate(@Valid @RequestBody GenerateCommandRequest request) {
        return ApiResponse.ok(commandService.generate(request));
    }

    @PostMapping("/tasks/{taskId}/confirm-and-execute")
    public ApiResponse<CommandTask> confirmAndExecute(@PathVariable Long taskId,
                                                      @Valid @RequestBody ConfirmExecuteRequest request) {
        return ApiResponse.ok(commandService.confirmAndExecute(taskId, request));
    }

    @GetMapping("/tasks/{taskId}")
    public ApiResponse<CommandTask> getTask(@PathVariable Long taskId) {
        return ApiResponse.ok(commandService.getTask(taskId));
    }
}
